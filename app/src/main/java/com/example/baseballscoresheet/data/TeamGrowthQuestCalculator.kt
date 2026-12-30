package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.components.GameOutcomeBadgeLogic
import com.example.baseballscoresheet.ui.components.GameResultBadgeType
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 野球ゲーム風「チーム成長年表＆協力クエスト」の算出ロジック。
 * プレー結果の分類は必ず PlayClassification を単一ソースとして参照する。
 */
object TeamGrowthQuestCalculator {

    private const val MAX_FIRST_HIT_MILESTONES = 10
    private val TEAM_GAME_MILESTONES = listOf(10, 20, 30, 50)
    private val TOURNAMENT_HIGHLIGHT_KEYWORDS = listOf(
        "優勝", "準優勝", "ベスト4", "ベスト４", "ベスト8", "ベスト８", "3位", "３位", "入賞", "決勝"
    )

    private data class PeriodAcc(
        var games: Int = 0,
        var wins: Int = 0,
        var losses: Int = 0,
        var draws: Int = 0,
        var runsScored: Int = 0,
        var runsAllowed: Int = 0,
        var pa: Int = 0,
        var ab: Int = 0,
        var hits: Int = 0,
        var totalBases: Int = 0,
        var triples: Int = 0,
        var walks: Int = 0,
        var hbp: Int = 0,
        var sacFlies: Int = 0,
        var stolenBases: Int = 0,
        var outsRecorded: Int = 0,
        var hitsAllowed: Int = 0,
        var pitchingRunsAllowed: Int = 0,
        var earnedRuns: Int = 0,
        var pitchingWalks: Int = 0,
        var pitchingStrikeouts: Int = 0,
        var errors: Int = 0,
        var scoreRecordedGames: Int = 0
    )

    fun calculate(
        teams: List<Team>,
        players: List<Player>,
        games: List<Game>,
        pitchRecords: List<PitchRecord>,
        filter: StatsFilterConfig,
        snapshot: TeamStatsSnapshot,
        customQuestTargets: Map<String, Int> = emptyMap(),
        referenceDate: Calendar = Calendar.getInstance(),
        currentSeason: TeamSeason? = null
    ): TeamGrowthSummary {
        val myTeam = snapshot.myTeam ?: teams.firstOrNull { it.isMyTeam }
        val currentPower = evaluateTeamPowerFromSnapshot(snapshot)
        val (teamTitle, teamTitleDescription) = determineTeamTitle(currentPower, snapshot.record.games)
        val quests = buildCoopQuests(snapshot, customQuestTargets)

        if (myTeam == null) {
            return TeamGrowthSummary(
                teamTitle = teamTitle,
                teamTitleDescription = teamTitleDescription,
                currentPower = currentPower,
                growthTimeline = emptyList(),
                milestones = emptyList(),
                quests = quests
            )
        }

        val teamMap = teams.associateBy { it.id }
        val myPlayerMap = players.filter { it.teamId == myTeam.id && !it.isTemporary }.associateBy { it.id }
        val recordsByGame = pitchRecords.groupBy { it.gameId }
        val dateBounds = resolveDateBounds(filter, referenceDate, currentSeason)
        val filteredGamesAsc = filterGames(games, recordsByGame, myTeam.id, filter, dateBounds)
            .sortedWith(compareBy<Game> { it.date }.thenBy { it.id })

        return TeamGrowthSummary(
            teamTitle = teamTitle,
            teamTitleDescription = teamTitleDescription,
            currentPower = currentPower,
            growthTimeline = buildGrowthTimeline(filteredGamesAsc, myTeam.id, recordsByGame, filter),
            milestones = extractMilestones(filteredGamesAsc, myTeam.id, teamMap, myPlayerMap, recordsByGame),
            quests = quests
        )
    }

    internal fun evaluateTeamPowerFromSnapshot(snapshot: TeamStatsSnapshot): TeamPowerRadar {
        val games = snapshot.record.games
        val batting = snapshot.teamBatting
        val pitching = snapshot.teamPitching
        if (games <= 0 && batting.pa <= 0 && pitching.outsRecorded <= 0) {
            return TeamPowerRadar(0, 0, 0, 0, 0)
        }
        val totalErrors = snapshot.defenseErrorsByPosition.sumOf { it.totalErrors }
        val hasTrackedDefense = snapshot.defenseErrorsByPosition.isNotEmpty() ||
            snapshot.record.recentGames.any { !it.isManual }

        return evaluateTeamPower(
            games = games.coerceAtLeast(1),
            runsScored = snapshot.record.runsScored,
            runsAllowed = snapshot.record.runsAllowed,
            pa = batting.pa,
            ab = batting.ab,
            avg = batting.avg,
            slg = batting.slg,
            obp = batting.obp,
            bbAndHbp = batting.bbAndHbp,
            stolenBases = batting.stolenBases,
            triples = batting.triples,
            outsRecorded = pitching.outsRecorded,
            era = pitching.era,
            whip = pitching.whip,
            kPerBase = pitching.kPerBase,
            totalErrors = totalErrors,
            hasTrackedDefense = hasTrackedDefense
        )
    }

    internal fun determineTeamTitle(power: TeamPowerRadar, gamesPlayed: Int): Pair<String, String> {
        if (gamesPlayed <= 0 || power.overallScore < 35) {
            return "🌱 成長中の新星チーム" to "これから経験を積んで力を伸ばしていく伸びしろ満点のチームです。"
        }
        val axes = power.axisValues
        val maxVal = axes.maxOrNull() ?: 0
        val minVal = axes.minOrNull() ?: 0
        val spread = maxVal - minVal

        if (power.overallScore >= 70 && spread <= 14) {
            return "👑 攻守万能のバランス軍団" to "打撃・投手・走塁・守備・出塁すべてが高水準で揃った総合力の高いチームです。"
        }
        if (gamesPlayed < 3 && power.overallScore < 55) {
            return "🌱 成長中の新星チーム" to "試合を重ねるごとにチームカラーが見えてくる期待のチームです。"
        }
        val defensePitchingPeak = maxOf(power.pitching, power.defense)
        if (maxVal >= 60) {
            return when {
                power.batting == maxVal ->
                    "🔥 破壊力抜群の強打線" to "鋭いスイングと長打力で相手を圧倒する攻撃型チームです。"
                power.running == maxVal ->
                    "⚡ 電光石火の機動力野球" to "積極的な盗塁と次の塁を狙う走塁で相手守備を揺さぶるスピード軍団です。"
                defensePitchingPeak == maxVal ->
                    "🛡️ 鉄壁の守り勝つチーム" to "安定した投手力と堅実な守備でロースコアの接戦をものにするチームです。"
                power.obp == maxVal ->
                    "👁️ 粘り強い選球眼打線" to "ボールをよく見て四死球と出塁を重ね、じっくりチャンスを作るチームです。"
                else ->
                    "👑 攻守万能のバランス軍団" to "大きな弱点がなく、チーム全員の力で戦うバランス型チームです。"
            }
        }
        return if (power.overallScore >= 52 && spread <= 16) {
            "👑 攻守万能のバランス軍団" to "大きな弱点がなく、チーム全員の力で戦うバランス型チームです。"
        } else {
            "🌱 成長中の新星チーム" to "一戦ごとに課題と収穫を積み上げながら着実にレベルアップしているチームです。"
        }
    }

    private fun evaluateTeamPower(
        games: Int,
        runsScored: Int,
        runsAllowed: Int,
        pa: Int,
        ab: Int,
        avg: Double?,
        slg: Double?,
        obp: Double?,
        bbAndHbp: Int,
        stolenBases: Int,
        triples: Int,
        outsRecorded: Int,
        era: Double?,
        whip: Double?,
        kPerBase: Double?,
        totalErrors: Int,
        hasTrackedDefense: Boolean
    ): TeamPowerRadar {
        val safeGames = games.coerceAtLeast(1).toDouble()
        val runsPerGame = runsScored / safeGames
        val runsAllowedPerGame = runsAllowed / safeGames

        val runsScore = linearScale(runsPerGame, 0.5, 11.0, 22.0, 99.0)
        val battingScore = if (ab > 0 && avg != null && slg != null) {
            linearScale(avg, 0.120, 0.430, 22.0, 99.0) * 0.45 +
                linearScale(slg, 0.160, 0.620, 22.0, 99.0) * 0.30 +
                runsScore * 0.25
        } else {
            runsScore
        }

        val raScore = inverseLinearScale(runsAllowedPerGame, 0.5, 11.0, 96.0, 20.0)
        val pitchingScore = if (outsRecorded > 0 && era != null && whip != null) {
            inverseLinearScale(era, 0.5, 9.5, 98.0, 20.0) * 0.50 +
                inverseLinearScale(whip, 0.75, 3.20, 98.0, 20.0) * 0.30 +
                linearScale(kPerBase ?: 0.0, 0.5, 10.5, 25.0, 99.0) * 0.20
        } else {
            raScore
        }

        val speedIndex = (stolenBases / safeGames) + (triples / safeGames) * 1.2
        val runningScore = linearScale(speedIndex, 0.0, 5.5, 28.0, 99.0) * 0.80 +
            linearScale(runsPerGame, 0.5, 10.0, 25.0, 90.0) * 0.20

        val defenseScore = if (hasTrackedDefense) {
            inverseLinearScale(totalErrors / safeGames, 0.0, 5.0, 96.0, 22.0) * 0.72 + raScore * 0.28
        } else {
            inverseLinearScale(runsAllowedPerGame, 0.5, 10.5, 90.0, 25.0)
        }

        val obpScore = if (pa > 0 && obp != null) {
            linearScale(obp, 0.180, 0.560, 22.0, 99.0) * 0.68 +
                linearScale(bbAndHbp.toDouble() / pa, 0.03, 0.32, 24.0, 99.0) * 0.32
        } else {
            linearScale(runsPerGame, 0.5, 10.0, 25.0, 92.0)
        }

        return TeamPowerRadar(
            batting = battingScore.roundToInt().coerceIn(0, 99),
            pitching = pitchingScore.roundToInt().coerceIn(0, 99),
            running = runningScore.roundToInt().coerceIn(0, 99),
            defense = defenseScore.roundToInt().coerceIn(0, 99),
            obp = obpScore.roundToInt().coerceIn(0, 99)
        )
    }

    private fun buildGrowthTimeline(
        gamesAsc: List<Game>,
        myTeamId: Long,
        recordsByGame: Map<Long, List<PitchRecord>>,
        filter: StatsFilterConfig
    ): List<TeamGrowthPeriodPoint> {
        val gamesByMonth = linkedMapOf<String, MutableList<Game>>()
        for (game in gamesAsc) {
            if (game.date.length >= 7) {
                gamesByMonth.getOrPut(game.date.substring(0, 7)) { mutableListOf() }.add(game)
            }
        }
        if (gamesByMonth.isEmpty()) return emptyList()

        val multiYear = gamesByMonth.keys.mapNotNull { it.take(4).toIntOrNull() }.toSet().size > 1
        val acc = PeriodAcc()
        return gamesByMonth.map { (ym, monthGames) ->
            for (game in monthGames) {
                accumulateGameIntoPeriod(acc, game, myTeamId, recordsByGame[game.id].orEmpty().sortedBy { it.id })
            }
            val winPct = if (acc.wins + acc.losses > 0) acc.wins.toDouble() / (acc.wins + acc.losses) else null
            TeamGrowthPeriodPoint(
                periodKey = ym,
                periodLabel = formatMonthLabel(ym, multiYear),
                games = acc.games,
                wins = acc.wins,
                losses = acc.losses,
                draws = acc.draws,
                winPct = winPct,
                power = evaluatePeriodAccPower(acc, filter)
            )
        }
    }

    private fun accumulateGameIntoPeriod(
        acc: PeriodAcc,
        game: Game,
        myTeamId: Long,
        gameRecords: List<PitchRecord>
    ) {
        val myTeamIsHome = game.homeTeamId == myTeamId
        if (gameRecords.isNotEmpty()) {
            acc.games += 1
            acc.scoreRecordedGames += 1
            val myAttackIsTop = !myTeamIsHome
            var myScore = 0
            var oppScore = 0
            val pitchingTracker = PitchingResponsibilityTracker()
            var currentDefHalfKey: Pair<Int, Boolean>? = null
            for (rec in gameRecords.sortedBy { it.id }) {
                if (rec.isTop == myAttackIsTop) {
                    if (currentDefHalfKey != null) {
                        pitchingTracker.reset()
                        currentDefHalfKey = null
                    }
                    myScore += rec.runsScored
                    if (PlayClassification.isPlateAppearance(rec)) {
                        acc.pa += 1
                        val isWalk = PlayClassification.isWalk(rec)
                        val isHbp = PlayClassification.isHbp(rec)
                        val isSacHit = PlayClassification.isSacHit(rec)
                        val isSacFly = PlayClassification.isSacFly(rec)
                        val isInterf = PlayClassification.isInterference(rec)
                        if (isWalk) acc.walks += 1
                        if (isHbp) acc.hbp += 1
                        if (isSacFly) acc.sacFlies += 1
                        val isWalkOrHbp = isWalk || isHbp
                        val isSacOrInterf = isSacHit || isSacFly || isInterf
                        if (!isWalkOrHbp && !isSacOrInterf) acc.ab += 1
                        if (PlayClassification.isHit(rec)) {
                            acc.hits += 1
                            val bases = resolveHitBases(rec)
                            acc.totalBases += bases
                            if (bases == 3) acc.triples += 1
                        }
                    }
                    acc.stolenBases += countStolenBases(rec)
                } else {
                    val halfKey = rec.inning to rec.isTop
                    if (currentDefHalfKey != null && currentDefHalfKey != halfKey) {
                        pitchingTracker.reset()
                    }
                    currentDefHalfKey = halfKey
                    val isInningChange = rec.eventType == PitchRecord.EVENT_INNING_CHANGE || rec.pitchResult == "チェンジ"
                    val isSubstitution = rec.eventType == PitchRecord.EVENT_SUBSTITUTION || rec.pitchResult == "選手交代"
                    when {
                        isInningChange -> {
                            pitchingTracker.reset()
                            currentDefHalfKey = null
                        }
                        isSubstitution -> {
                            val subBase = rec.subBase
                            val subNewId = rec.subNewPlayerId
                            if (subBase != null && subNewId != null && subBase in 1..3) {
                                if (subNewId > 0L) pitchingTracker.onPinchRunner(subBase, subNewId)
                            } else if (subNewId != null && rec.batterId > 0L) {
                                pitchingTracker.onPinchHitter(rec.batterId, subNewId)
                            }
                        }
                        else -> {
                            val resp = pitchingTracker.processPlay(rec)
                            oppScore += rec.runsScored.coerceAtLeast(0)
                            acc.outsRecorded += resp.outsAdded
                            for (attr in resp.runAttributions) {
                                acc.pitchingRunsAllowed += attr.runsAllowed
                                acc.earnedRuns += attr.earnedRuns
                            }
                            if (PlayClassification.isHit(rec)) acc.hitsAllowed += 1
                            if (PlayClassification.isWalk(rec)) acc.pitchingWalks += 1
                            if (PlayClassification.isStrikeout(rec)) acc.pitchingStrikeouts += 1
                            acc.errors += countDefensiveErrors(rec)
                        }
                    }
                }
            }
            acc.runsScored += myScore
            acc.runsAllowed += oppScore
            when (resolveGameOutcome(myScore, oppScore, game.endReason)) {
                GameOutcome.WIN -> acc.wins += 1
                GameOutcome.LOSS -> acc.losses += 1
                GameOutcome.DRAW -> acc.draws += 1
            }
            return
        }

        val manual = game.manualStats ?: return
        val gameCount = manual.gameCountOverride.coerceAtLeast(0)
        if (gameCount == 0) return
        acc.games += gameCount
        acc.runsScored += manual.myTeamScore
        acc.runsAllowed += manual.opponentScore
        if (manual.winsOverride != null || manual.lossesOverride != null || manual.drawsOverride != null) {
            acc.wins += (manual.winsOverride ?: 0).coerceAtLeast(0)
            acc.losses += (manual.lossesOverride ?: 0).coerceAtLeast(0)
            acc.draws += (manual.drawsOverride ?: 0).coerceAtLeast(0)
        } else {
            when (resolveGameOutcome(manual.myTeamScore, manual.opponentScore, game.endReason)) {
                GameOutcome.WIN -> acc.wins += gameCount
                GameOutcome.LOSS -> acc.losses += gameCount
                GameOutcome.DRAW -> acc.draws += gameCount
            }
        }
        for (line in manual.batterLines) {
            acc.pa += line.pa; acc.ab += line.ab; acc.hits += line.hits
            acc.totalBases += line.totalBases; acc.triples += line.triples
            acc.walks += line.walks; acc.hbp += line.hbp
            acc.sacFlies += line.sacFlies; acc.stolenBases += line.stolenBases
        }
        for (line in manual.pitcherLines) {
            acc.outsRecorded += line.outsRecorded; acc.hitsAllowed += line.hitsAllowed
            acc.pitchingRunsAllowed += line.runsAllowed
            acc.earnedRuns += line.earnedRuns ?: line.runsAllowed
            acc.pitchingWalks += line.walks; acc.pitchingStrikeouts += line.strikeouts
        }
    }

    private fun evaluatePeriodAccPower(acc: PeriodAcc, filter: StatsFilterConfig): TeamPowerRadar {
        if (acc.games <= 0 && acc.pa <= 0 && acc.outsRecorded <= 0) return TeamPowerRadar(0, 0, 0, 0, 0)
        val avg = if (acc.ab > 0) acc.hits.toDouble() / acc.ab else null
        val slg = if (acc.ab > 0) acc.totalBases.toDouble() / acc.ab else null
        val obpDenom = acc.ab + acc.walks + acc.hbp + acc.sacFlies
        val obp = if (obpDenom > 0) ((acc.hits + acc.walks + acc.hbp).toDouble() / obpDenom).coerceIn(0.0, 1.0) else null
        val innings = acc.outsRecorded / 3.0
        val eraRuns = if (filter.eraRunBasis == EraRunBasis.EARNED_RUNS) acc.earnedRuns else acc.pitchingRunsAllowed
        val era = if (acc.outsRecorded > 0) (eraRuns * filter.baseInnings.toDouble()) / innings else null
        val whip = if (acc.outsRecorded > 0) (acc.hitsAllowed + acc.pitchingWalks).toDouble() / innings else null
        val kPerBase = if (acc.outsRecorded > 0) (acc.pitchingStrikeouts * filter.baseInnings.toDouble()) / innings else null

        return evaluateTeamPower(
            games = acc.games.coerceAtLeast(1),
            runsScored = acc.runsScored,
            runsAllowed = acc.runsAllowed,
            pa = acc.pa,
            ab = acc.ab,
            avg = avg,
            slg = slg,
            obp = obp,
            bbAndHbp = acc.walks + acc.hbp,
            stolenBases = acc.stolenBases,
            triples = acc.triples,
            outsRecorded = acc.outsRecorded,
            era = era,
            whip = whip,
            kPerBase = kPerBase,
            totalErrors = acc.errors,
            hasTrackedDefense = acc.scoreRecordedGames > 0
        )
    }

    private fun extractMilestones(
        gamesAsc: List<Game>,
        myTeamId: Long,
        teamMap: Map<Long, Team>,
        myPlayerMap: Map<Long, Player>,
        recordsByGame: Map<Long, List<PitchRecord>>
    ): List<TeamTimelineMilestone> {
        val coreMilestones = mutableListOf<TeamTimelineMilestone>()
        val firstHitMilestones = mutableListOf<TeamTimelineMilestone>()
        var hasFirstWin = false
        var currentStreak = 0
        var streakStartDate = ""
        var streakEndDate = ""
        var streakSeq = 0
        var cumGames = 0; var cumWins = 0; var cumLosses = 0; var cumDraws = 0
        val reachedGameMilestones = mutableSetOf<Int>()
        val firstHitPlayerIds = mutableSetOf<Long>()
        val firstHrPlayerIds = mutableSetOf<Long>()

        fun flushWinStreakIfQualified() {
            if (currentStreak >= 3) {
                streakSeq += 1
                coreMilestones.add(
                    TeamTimelineMilestone(
                        id = "win_streak_${streakSeq}_${streakEndDate}",
                        date = streakEndDate,
                        title = "${currentStreak}連勝を達成！",
                        subtitle = "${streakStartDate}〜${streakEndDate}（${currentStreak}試合連続勝利）",
                        kind = TimelineMilestoneKind.WIN_STREAK,
                        badgeEmoji = "🔥"
                    )
                )
            }
            currentStreak = 0; streakStartDate = ""; streakEndDate = ""
        }

        for (game in gamesAsc) {
            val myTeamIsHome = game.homeTeamId == myTeamId
            val opponentName = teamMap[if (myTeamIsHome) game.visitorTeamId else game.homeTeamId]?.name ?: "相手チーム"
            val gameRecords = recordsByGame[game.id].orEmpty().sortedBy { it.id }
            val manual = game.manualStats

            val myScore: Int
            val oppScore: Int
            val gameCount: Int
            val outcome: GameOutcome?
            if (gameRecords.isNotEmpty()) {
                val myAttackIsTop = !myTeamIsHome
                myScore = gameRecords.filter { it.isTop == myAttackIsTop }.sumOf { it.runsScored }
                oppScore = gameRecords.filter { it.isTop != myAttackIsTop }.sumOf { it.runsScored }
                gameCount = 1
                outcome = resolveGameOutcome(myScore, oppScore, game.endReason)
            } else if (manual != null) {
                myScore = manual.myTeamScore
                oppScore = manual.opponentScore
                gameCount = manual.gameCountOverride.coerceAtLeast(0)
                if (gameCount == 0) return@mapNotNull null
                outcome = if (manual.winsOverride != null || manual.lossesOverride != null || manual.drawsOverride != null) {
                    val w = manual.winsOverride ?: 0; val l = manual.lossesOverride ?: 0; val d = manual.drawsOverride ?: 0
                    when {
                        w > 0 && l == 0 && d == 0 -> GameOutcome.WIN
                        l > 0 && w == 0 && d == 0 -> GameOutcome.LOSS
                        d > 0 && w == 0 && l == 0 -> GameOutcome.DRAW
                        else -> null
                    }
                } else {
                    resolveGameOutcome(myScore, oppScore, game.endReason)
                }
            } else {
                continue
            }

            cumGames += gameCount
            val hasOutcomeOverride = manual != null &&
                (manual.winsOverride != null || manual.lossesOverride != null || manual.drawsOverride != null)
            if (gameRecords.isEmpty() && hasOutcomeOverride && manual != null) {
                cumWins += (manual.winsOverride ?: 0).coerceAtLeast(0)
                cumLosses += (manual.lossesOverride ?: 0).coerceAtLeast(0)
                cumDraws += (manual.drawsOverride ?: 0).coerceAtLeast(0)
            } else {
                when (outcome) {
                    GameOutcome.WIN -> cumWins += gameCount
                    GameOutcome.LOSS -> cumLosses += gameCount
                    GameOutcome.DRAW -> cumDraws += gameCount
                    null -> Unit
                }
            }

            if (!hasFirstWin && outcome == GameOutcome.WIN) {
                hasFirstWin = true
                coreMilestones.add(
                    TeamTimelineMilestone(
                        id = "first_win_${game.id}",
                        date = game.date,
                        title = "チーム初勝利！",
                        subtitle = "対 $opponentName ($myScore - $oppScore)",
                        kind = TimelineMilestoneKind.FIRST_WIN,
                        badgeEmoji = "🎉"
                    )
                )
            }

            if (gameCount == 1 && outcome == GameOutcome.WIN) {
                if (currentStreak == 0) streakStartDate = game.date
                currentStreak += 1
                streakEndDate = game.date
            } else {
                flushWinStreakIfQualified()
            }

            val tournament = game.tournamentName.trim()
            if (tournament.isNotEmpty()) {
                val matchedKeyword = TOURNAMENT_HIGHLIGHT_KEYWORDS.firstOrNull { kw ->
                    game.memo.contains(kw) || tournament.contains(kw)
                }
                if (matchedKeyword != null) {
                    val memoText = game.memo.trim().take(40)
                    val sub = if (memoText.isNotEmpty()) "$memoText（対 $opponentName $myScore-$oppScore）"
                    else "対 $opponentName ($myScore - $oppScore)"
                    coreMilestones.add(
                        TeamTimelineMilestone(
                            id = "tournament_${game.id}",
                            date = game.date,
                            title = "$tournament $matchedKeyword！",
                            subtitle = sub,
                            kind = TimelineMilestoneKind.TOURNAMENT_HIGHLIGHT,
                            badgeEmoji = "🏆"
                        )
                    )
                } else if (outcome == GameOutcome.WIN) {
                    coreMilestones.add(
                        TeamTimelineMilestone(
                            id = "tournament_${game.id}",
                            date = game.date,
                            title = "$tournament で勝利！",
                            subtitle = "対 $opponentName ($myScore - $oppScore)",
                            kind = TimelineMilestoneKind.TOURNAMENT_HIGHLIGHT,
                            badgeEmoji = "🏟️"
                        )
                    )
                }
            }

            recordPlayerHitAndHrMilestones(
                game = game,
                myTeamIsHome = myTeamIsHome,
                opponentName = opponentName,
                gameRecords = gameRecords,
                manual = manual,
                myPlayerMap = myPlayerMap,
                firstHitPlayerIds = firstHitPlayerIds,
                firstHrPlayerIds = firstHrPlayerIds,
                firstHitOut = firstHitMilestones,
                firstHrOut = coreMilestones
            )

            for (target in TEAM_GAME_MILESTONES) {
                if (cumGames >= target && reachedGameMilestones.add(target)) {
                    val drawSuffix = if (cumDraws > 0) "${cumDraws}分" else ""
                    coreMilestones.add(
                        TeamTimelineMilestone(
                            id = "team_games_${target}_${game.id}",
                            date = game.date,
                            title = "チーム通算${target}試合到達！",
                            subtitle = "通算成績 ${cumWins}勝${cumLosses}敗$drawSuffix",
                            kind = TimelineMilestoneKind.TEAM_MILESTONE,
                            badgeEmoji = "🚩"
                        )
                    )
                }
            }
        }

        flushWinStreakIfQualified()
        val trimmedFirstHits = firstHitMilestones.takeLast(MAX_FIRST_HIT_MILESTONES)
        return (coreMilestones + trimmedFirstHits).sortedWith(
            compareByDescending<TeamTimelineMilestone> { it.date }
                .thenBy { milestonePriority(it.kind) }
                .thenBy { it.id }
        )
    }

    private fun recordPlayerHitAndHrMilestones(
        game: Game,
        myTeamIsHome: Boolean,
        opponentName: String,
        gameRecords: List<PitchRecord>,
        manual: ManualGameStats?,
        myPlayerMap: Map<Long, Player>,
        firstHitPlayerIds: MutableSet<Long>,
        firstHrPlayerIds: MutableSet<Long>,
        firstHitOut: MutableList<TeamTimelineMilestone>,
        firstHrOut: MutableList<TeamTimelineMilestone>
    ) {
        fun addHit(player: Player) {
            if (firstHitPlayerIds.add(player.id)) {
                firstHitOut.add(
                    TeamTimelineMilestone(
                        id = "first_hit_${player.id}_${game.id}",
                        date = game.date,
                        title = "${player.name} 初ヒット！",
                        subtitle = "対 $opponentName",
                        kind = TimelineMilestoneKind.FIRST_HIT,
                        badgeEmoji = "⚾"
                    )
                )
            }
        }
        fun addHr(player: Player) {
            if (firstHrPlayerIds.add(player.id)) {
                firstHrOut.add(
                    TeamTimelineMilestone(
                        id = "first_hr_${player.id}_${game.id}",
                        date = game.date,
                        title = "${player.name} 初本塁打！",
                        subtitle = "対 $opponentName",
                        kind = TimelineMilestoneKind.FIRST_HR,
                        badgeEmoji = "💥"
                    )
                )
            }
        }
        if (gameRecords.isNotEmpty()) {
            val myAttackIsTop = !myTeamIsHome
            for (rec in gameRecords) {
                val player = if (rec.isTop == myAttackIsTop && PlayClassification.isHit(rec)) {
                    myPlayerMap[rec.batterId]
                } else {
                    null
                }
                if (player != null) {
                    addHit(player)
                    if (rec.playResultDetail?.contains("本塁打") == true) addHr(player)
                }
            }
        } else if (manual != null) {
            for (line in manual.batterLines) {
                val player = myPlayerMap[line.playerId] ?: continue
                if (line.hits > 0) addHit(player)
                if (line.homeRuns > 0) addHr(player)
            }
        }
    }

    private fun buildCoopQuests(
        snapshot: TeamStatsSnapshot,
        customQuestTargets: Map<String, Int>
    ): List<TeamCoopQuest> {
        fun quest(
            id: String,
            defaultTarget: Int,
            titleBuilder: (Int) -> String,
            description: String,
            currentValue: Int,
            unit: String
        ): TeamCoopQuest {
            val custom = customQuestTargets[id]?.takeIf { it > 0 }
            val target = custom ?: defaultTarget
            return TeamCoopQuest(
                id = id,
                title = titleBuilder(target),
                description = description,
                currentValue = currentValue.coerceAtLeast(0),
                targetValue = target,
                defaultTargetValue = defaultTarget,
                unit = unit,
                isCustomTarget = custom != null
            )
        }
        return listOf(
            quest(TeamQuestIds.TEAM_HITS, 100, { "みんなで${it}安打" }, "チーム全員でヒットを積み重ねよう", snapshot.teamBatting.hits, "安打"),
            quest(TeamQuestIds.TEAM_SB, 50, { "チーム通算${it}盗塁" }, "積極的な走塁で次の塁を奪おう", snapshot.teamBatting.stolenBases, "盗塁"),
            quest(TeamQuestIds.TEAM_WALKS, 30, { "みんなで四球${it}個" }, "ボールをよく見てチャンスを広げよう", snapshot.teamBatting.walks, "四球"),
            quest(TeamQuestIds.TEAM_GAMES, 10, { "試合${it}試合完走" }, "一戦一戦を大切に戦い抜こう", snapshot.record.games, "試合"),
            quest(TeamQuestIds.TEAM_RUNS, 50, { "みんなで${it}得点" }, "打線をつないでホームへ還そう", snapshot.record.runsScored, "得点"),
            quest(TeamQuestIds.TEAM_SO, 50, { "投手陣で${it}奪三振" }, "強気のピッチングで三振を奪おう", snapshot.teamPitching.strikeouts, "奪三振")
        )
    }

    private fun filterGames(
        games: List<Game>,
        recordsByGame: Map<Long, List<PitchRecord>>,
        myTeamId: Long,
        filter: StatsFilterConfig,
        dateBounds: Pair<String?, String?>
    ): List<Game> {
        val baseFiltered = games.filter { game ->
            (game.homeTeamId == myTeamId || game.visitorTeamId == myTeamId) &&
                (game.isFinished || game.manualStats != null) &&
                matchesGameType(game, filter.gameType) &&
                SeasonLogic.isDateInBounds(game.date, dateBounds.first, dateBounds.second) &&
                (filter.tournamentName.isBlank() || game.tournamentName.trim() == filter.tournamentName.trim()) &&
                (filter.divisionId == null || game.divisionId == filter.divisionId)
        }.sortedWith(compareByDescending<Game> { it.date }.thenByDescending { it.id })

        return filter.recentGamesLimit?.takeIf { it > 0 }?.let { limit ->
            baseFiltered.filterNot { g ->
                recordsByGame[g.id].isNullOrEmpty() && (g.manualStats?.gameCountOverride ?: 0) != 1
            }.take(limit)
        } ?: baseFiltered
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
        currentSeason: TeamSeason?
    ): Pair<String?, String?> {
        val year = ref.get(Calendar.YEAR)
        val month = ref.get(Calendar.MONTH) + 1
        return when (filter.period) {
            StatsPeriodFilter.THIS_FISCAL_YEAR -> SeasonLogic.resolveFiscalYearDateBounds(currentSeason, ref)
            StatsPeriodFilter.ALL -> null to null
            StatsPeriodFilter.THIS_YEAR ->
                String.format(Locale.US, "%04d-01-01", year) to String.format(Locale.US, "%04d-12-31", year)
            StatsPeriodFilter.THIS_MONTH -> {
                val cal = (ref.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
                val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                String.format(Locale.US, "%04d-%02d-01", year, month) to
                    String.format(Locale.US, "%04d-%02d-%02d", year, month, lastDay)
            }
            StatsPeriodFilter.LAST_MONTH -> {
                val cal = (ref.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, -1) }
                val ly = cal.get(Calendar.YEAR); val lm = cal.get(Calendar.MONTH) + 1
                val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                String.format(Locale.US, "%04d-%02d-01", ly, lm) to
                    String.format(Locale.US, "%04d-%02d-%02d", ly, lm, lastDay)
            }
            StatsPeriodFilter.CUSTOM ->
                filter.customStartDate.takeIf { it.isNotBlank() } to filter.customEndDate.takeIf { it.isNotBlank() }
        }
    }

    private fun resolveGameOutcome(myScore: Int, oppScore: Int, endReason: String): GameOutcome =
        when (GameOutcomeBadgeLogic.resolveOutcome(myScore, oppScore, endReason)) {
            GameResultBadgeType.WIN -> GameOutcome.WIN
            GameResultBadgeType.LOSS -> GameOutcome.LOSS
            else -> GameOutcome.DRAW
        }

    private fun resolveHitBases(record: PitchRecord): Int {
        val detail = record.playResultDetail ?: return 1
        return when {
            detail.contains("本塁打") -> 4
            detail == "三塁打" -> 3
            detail.contains("二塁打") -> 2
            else -> 1
        }
    }

    private fun countStolenBases(record: PitchRecord): Int {
        if (record.runnerMovements.isNotEmpty()) {
            return record.runnerMovements.count { PlayClassification.isStolenBaseMovement(record, it) }
        }
        return if (record.playResultDetail in PlayClassification.STEAL_EVENT_DETAILS) 1 else 0
    }

    private fun countDefensiveErrors(record: PitchRecord): Int = when {
        record.errorFielder != null -> if (record.secondaryErrorFielder != null) 2 else 1
        PlayClassification.effectivePlayResultType(record) == "エラー" -> 1
        else -> 0
    }

    private fun formatMonthLabel(yearMonth: String, multiYear: Boolean): String {
        val parts = yearMonth.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull()
        val month = parts.getOrNull(1)?.toIntOrNull()
        if (year == null || month == null) return yearMonth
        return if (multiYear) String.format(Locale.US, "%02d/%d", year % 100, month) else "${month}月"
    }

    private fun milestonePriority(kind: TimelineMilestoneKind): Int = when (kind) {
        TimelineMilestoneKind.TOURNAMENT_HIGHLIGHT -> 0
        TimelineMilestoneKind.FIRST_WIN -> 1
        TimelineMilestoneKind.WIN_STREAK -> 2
        TimelineMilestoneKind.TEAM_MILESTONE -> 3
        TimelineMilestoneKind.FIRST_HR -> 4
        TimelineMilestoneKind.FIRST_HIT -> 5
    }

    private fun linearScale(v: Double, minV: Double, maxV: Double, outMin: Double, outMax: Double): Double {
        if (maxV <= minV) return outMin
        return outMin + ((v - minV) / (maxV - minV)).coerceIn(0.0, 1.0) * (outMax - outMin)
    }

    private fun inverseLinearScale(v: Double, bestV: Double, worstV: Double, outBest: Double, outWorst: Double): Double {
        if (worstV <= bestV) return outWorst
        return outBest - ((v - bestV) / (worstV - bestV)).coerceIn(0.0, 1.0) * (outBest - outWorst)
    }
}
