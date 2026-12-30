package com.example.baseballscoresheet.data

import java.util.Calendar
import java.util.Locale

enum class StatsPeriodFilter(val label: String) {
    THIS_FISCAL_YEAR("今年度"),
    ALL("全期間"),
    THIS_YEAR("今年"),
    THIS_MONTH("今月"),
    LAST_MONTH("先月"),
    CUSTOM("期間指定");

    companion object {
        fun fromKey(key: String): StatsPeriodFilter =
            entries.firstOrNull { it.name == key } ?: THIS_FISCAL_YEAR
    }
}

enum class StatsGameTypeFilter(val label: String) {
    ALL("すべて"),
    REGULAR("通常試合"),
    TEE_BALL("Tボール"),
    TOSS_BALL("トスボール")
}

enum class EraRunBasis(val label: String) {
    RUNS_ALLOWED("失点ベース"),
    EARNED_RUNS("自責点ベース")
}

data class StatsFilterConfig(
    val period: StatsPeriodFilter = StatsPeriodFilter.THIS_FISCAL_YEAR,
    val customStartDate: String = "", // "YYYY-MM-DD"
    val customEndDate: String = "",   // "YYYY-MM-DD"
    val gameType: StatsGameTypeFilter = StatsGameTypeFilter.ALL,
    val baseInnings: Int = 5,         // 5回 / 7回 / 9回換算
    val eraRunBasis: EraRunBasis = EraRunBasis.RUNS_ALLOWED,
    val tournamentName: String = "",  // 空なら全大会
    val divisionId: Long? = null,     // null なら全部門（チーム全体）
    val recentGamesLimit: Int? = null // null なら制限なし、正の整数なら直近N試合
)

enum class GameOutcome(val shortLabel: String) {
    WIN("勝"),
    LOSS("敗"),
    DRAW("分")
}

data class GameResultBrief(
    val gameId: Long,
    val date: String,
    val opponentName: String,
    val myScore: Int,
    val opponentScore: Int,
    val outcome: GameOutcome,
    val isManual: Boolean
)

data class TeamRecordSummary(
    val games: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val runsScored: Int = 0,
    val runsAllowed: Int = 0,
    val recentGames: List<GameResultBrief> = emptyList()
) {
    val winPct: Double?
        get() = if (wins + losses > 0) wins.toDouble() / (wins + losses) else null
    val runDiff: Int
        get() = runsScored - runsAllowed
}

data class BatterStats(
    val playerId: Long,
    val playerName: String,
    val uniformNumber: Int,
    val games: Int = 0,
    val pa: Int = 0,
    val ab: Int = 0,
    val hits: Int = 0,
    val singles: Int = 0,
    val doubles: Int = 0,
    val triples: Int = 0,
    val homeRuns: Int = 0,
    val walks: Int = 0,
    val hbp: Int = 0,
    val strikeouts: Int = 0,
    val runs: Int = 0,
    val rbi: Int = 0,
    val stolenBases: Int = 0,
    val sacHits: Int = 0,
    val sacFlies: Int = 0,
    // スコア記録限定の詳細指標（マニュアル登録分は母数に含めない）
    val rispAb: Int = 0,
    val rispHits: Int = 0,
    val trackedPitchesSeen: Int = 0,
    val trackedPaForPitches: Int = 0,
    val firstPitchAb: Int = 0,
    val firstPitchHits: Int = 0,
    val twoStrikeAb: Int = 0,
    val twoStrikeHits: Int = 0,
    val groundBalls: Int = 0,
    val flyBalls: Int = 0,
    val lineDrives: Int = 0,
    val leftDirection: Int = 0,
    val centerDirection: Int = 0,
    val rightDirection: Int = 0,
    val swingingStrikeouts: Int = 0,
    val calledStrikeouts: Int = 0,
    val hitOverCount: Int = 0,
    val hitGapCount: Int = 0,
    val hitFrontCount: Int = 0,
    val buntHitCount: Int = 0,
    val recentGames: List<RecentBatterGameBrief> = emptyList()
) {
    val bbAndHbp: Int get() = walks + hbp
    val totalBases: Int get() = singles + doubles * 2 + triples * 3 + homeRuns * 4
    val avgPaPerGame: Double? get() = if (games > 0) pa.toDouble() / games else null
    val avg: Double? get() = if (ab > 0) hits.toDouble() / ab else null
    val slg: Double? get() = if (ab > 0) totalBases.toDouble() / ab else null
    val obp: Double?
        get() {
            val denom = ab + walks + hbp + sacFlies
            return if (denom > 0) ((hits + walks + hbp).toDouble() / denom).coerceIn(0.0, 1.0) else null
        }
    val ops: Double?
        get() {
            val o = obp
            val s = slg
            return if (o != null && s != null) o + s else null
        }
    val iso: Double?
        get() {
            val s = slg
            val a = avg
            return if (s != null && a != null) (s - a).coerceAtLeast(0.0) else null
        }
    val babip: Double?
        get() {
            val denom = ab - strikeouts - homeRuns + sacFlies
            return if (denom > 0) (hits - homeRuns).coerceAtLeast(0).toDouble() / denom else null
        }
    val kRate: Double? get() = if (pa > 0) strikeouts.toDouble() / pa else null
    val bbPerK: Double?
        get() = if (strikeouts > 0) bbAndHbp.toDouble() / strikeouts else null
    val paPerK: Double?
        get() = if (strikeouts > 0) pa.toDouble() / strikeouts else null
    val rpPerGame: Double?
        get() = if (games > 0) (runs + rbi).toDouble() / games else null
    val rpPerPa: Double?
        get() = if (pa > 0) (runs + rbi).toDouble() / pa else null

    // スコア記録限定の新指標
    val rispAvg: Double? get() = if (rispAb > 0) rispHits.toDouble() / rispAb else null
    val pitchesPerPa: Double?
        get() = if (trackedPaForPitches > 0) trackedPitchesSeen.toDouble() / trackedPaForPitches else null
    val firstPitchAvg: Double?
        get() = if (firstPitchAb > 0) firstPitchHits.toDouble() / firstPitchAb else null
    val twoStrikeAvg: Double?
        get() = if (twoStrikeAb > 0) twoStrikeHits.toDouble() / twoStrikeAb else null
    val totalBattedBalls: Int get() = groundBalls + flyBalls + lineDrives
    val groundBallRate: Double?
        get() = if (totalBattedBalls > 0) groundBalls.toDouble() / totalBattedBalls else null
    val flyBallRate: Double?
        get() = if (totalBattedBalls > 0) flyBalls.toDouble() / totalBattedBalls else null
    val lineDriveRate: Double?
        get() = if (totalBattedBalls > 0) lineDrives.toDouble() / totalBattedBalls else null
    val totalDirections: Int get() = leftDirection + centerDirection + rightDirection
}

data class PitcherStats(
    val playerId: Long,
    val playerName: String,
    val uniformNumber: Int,
    val games: Int = 0,
    val outsRecorded: Int = 0,
    val pitchCount: Int = 0,
    val hitsAllowed: Int = 0,
    val runsAllowed: Int = 0,
    val earnedRuns: Int = 0,
    val strikeouts: Int = 0,
    val walks: Int = 0,
    val hbp: Int = 0,
    val baseInnings: Int = 5,
    val eraRunBasis: EraRunBasis = EraRunBasis.RUNS_ALLOWED,
    // スコア記録限定の詳細指標
    val trackedPitches: Int = 0,
    val strikePitches: Int = 0,
    val battersFaced: Int = 0,
    val trackedBattersFaced: Int = 0,
    val firstPitchStrikes: Int = 0,
    val groundOuts: Int = 0,
    val flyOuts: Int = 0,
    val wildPitches: Int = 0,
    val passedBalls: Int = 0,
    val last7DaysPitches: Int = 0,
    val lastAppearanceDate: String? = null,
    val lastAppearancePitches: Int = 0
) {
    val inningsPitched: Double get() = outsRecorded / 3.0
    val inningsDisplay: String
        get() {
            val safeOuts = outsRecorded.coerceAtLeast(0)
            return "${safeOuts / 3}.${safeOuts % 3}"
        }
    val avgInningsPerGame: Double?
        get() = if (games > 0) inningsPitched / games else null
    val bbAndHbp: Int get() = walks + hbp
    val era: Double?
        get() {
            if (outsRecorded <= 0) return null
            val runs = if (eraRunBasis == EraRunBasis.EARNED_RUNS) earnedRuns else runsAllowed
            return (runs * baseInnings.toDouble()) / inningsPitched
        }
    val whip: Double?
        get() = if (outsRecorded > 0) (hitsAllowed + walks).toDouble() / inningsPitched else null
    val kPerBase: Double?
        get() = if (outsRecorded > 0) (strikeouts * baseInnings.toDouble()) / inningsPitched else null
    val bbPerBase: Double?
        get() = if (outsRecorded > 0) (walks * baseInnings.toDouble()) / inningsPitched else null
    val bbHbpPerBase: Double?
        get() = if (outsRecorded > 0) (bbAndHbp * baseInnings.toDouble()) / inningsPitched else null
    val kPerBb: Double?
        get() = if (walks > 0) strikeouts.toDouble() / walks else null
    val kMinusBbPct: Double?
        get() {
            val effectiveBf = if (battersFaced > 0) battersFaced else outsRecorded + hitsAllowed + walks + hbp
            return if (effectiveBf > 0) (strikeouts - bbAndHbp).toDouble() / effectiveBf else null
        }
    val opw: Double?
        get() = if (bbAndHbp > 0) outsRecorded.toDouble() / bbAndHbp else null
    val kOutRate: Double?
        get() = if (outsRecorded > 0) strikeouts.toDouble() / outsRecorded else null
    val pitchesPerGame: Double?
        get() = if (games > 0 && pitchCount > 0) pitchCount.toDouble() / games else null
    val pitchesPerInning: Double?
        get() = if (outsRecorded > 0 && pitchCount > 0) pitchCount.toDouble() / inningsPitched else null

    // スコア記録限定の新指標
    val strikeRate: Double?
        get() = if (trackedPitches > 0) strikePitches.toDouble() / trackedPitches else null
    val firstPitchStrikeRate: Double?
        get() = if (trackedBattersFaced > 0) firstPitchStrikes.toDouble() / trackedBattersFaced else null
    val pitchesPerBatter: Double?
        get() = if (trackedBattersFaced > 0 && trackedPitches > 0) trackedPitches.toDouble() / trackedBattersFaced else null
    val goAoRatio: Double?
        get() = if (flyOuts > 0) groundOuts.toDouble() / flyOuts else null
}

data class MonthlyScorePoint(
    val yearMonth: String, // "YYYY-MM"
    val games: Int,
    val runsScored: Int,
    val runsAllowed: Int
)

data class OpponentRecordSummary(
    val opponentName: String,
    val games: Int,
    val wins: Int,
    val losses: Int,
    val draws: Int,
    val runsScored: Int,
    val runsAllowed: Int,
    val matchResults: List<GameResultBrief> = emptyList()
) {
    val winPct: Double?
        get() = if (wins + losses > 0) wins.toDouble() / (wins + losses) else null
    val runDiff: Int
        get() = runsScored - runsAllowed
}

data class PositionErrorStat(
    val position: Int,          // 1..9 (Tボール/トスボール時は 1..10)
    val totalErrors: Int,
    val throwingErrors: Int,
    val fieldingErrors: Int,
    val runImpactErrors: Int
)

data class InningTrendPoint(
    val inning: Int,
    val sampleGames: Int,
    val avgRunsScored: Double,
    val avgRunsAllowed: Double,
    val avgCumulativePitches: Double,
    val avgWalksAllowed: Double
)

data class BattingOrderStat(
    val battingOrder: Int,      // 1..9 (Tボール/トスボール/全員打ち時は 1..15)
    val pa: Int,
    val ab: Int,
    val hits: Int,
    val walksAndHbp: Int,
    val sacFlies: Int,
    val rbi: Int,
    val runs: Int
) {
    val avg: Double? get() = if (ab > 0) hits.toDouble() / ab else null
    val obp: Double? get() {
        val denom = ab + walksAndHbp + sacFlies
        return if (denom > 0) ((hits + walksAndHbp).toDouble() / denom).coerceIn(0.0, 1.0) else null
    }
}

data class RecentBatterGameBrief(
    val gameId: Long,
    val date: String,           // "YYYY-MM-DD"
    val ab: Int,
    val hits: Int
)

data class TeamStatsSnapshot(
    val myTeam: Team?,
    val filteredGameCount: Int,
    val record: TeamRecordSummary,
    val teamBatting: BatterStats,
    val teamPitching: PitcherStats,
    val batters: List<BatterStats>,
    val pitchers: List<PitcherStats>,
    val monthlyScores: List<MonthlyScorePoint> = emptyList(),
    val opponentRecords: List<OpponentRecordSummary> = emptyList(),
    val defenseErrorsByPosition: List<PositionErrorStat> = emptyList(),
    val inningTrends: List<InningTrendPoint> = emptyList(),
    val battingOrderStats: List<BattingOrderStat> = emptyList()
)

object StatsCalculator {

    private data class MutableBatterAcc(
        val playerId: Long,
        var games: Int = 0,
        var pa: Int = 0,
        var ab: Int = 0,
        var hits: Int = 0,
        var singles: Int = 0,
        var doubles: Int = 0,
        var triples: Int = 0,
        var homeRuns: Int = 0,
        var walks: Int = 0,
        var hbp: Int = 0,
        var strikeouts: Int = 0,
        var runs: Int = 0,
        var rbi: Int = 0,
        var stolenBases: Int = 0,
        var sacHits: Int = 0,
        var sacFlies: Int = 0,
        var rispAb: Int = 0,
        var rispHits: Int = 0,
        var trackedPitchesSeen: Int = 0,
        var trackedPaForPitches: Int = 0,
        var firstPitchAb: Int = 0,
        var firstPitchHits: Int = 0,
        var twoStrikeAb: Int = 0,
        var twoStrikeHits: Int = 0,
        var groundBalls: Int = 0,
        var flyBalls: Int = 0,
        var lineDrives: Int = 0,
        var leftDirection: Int = 0,
        var centerDirection: Int = 0,
        var rightDirection: Int = 0,
        var swingingStrikeouts: Int = 0,
        var calledStrikeouts: Int = 0,
        var hitOverCount: Int = 0,
        var hitGapCount: Int = 0,
        var hitFrontCount: Int = 0,
        var buntHitCount: Int = 0,
        val recentGames: MutableList<RecentBatterGameBrief> = mutableListOf()
    )

    private data class MutableOrderAcc(
        var pa: Int = 0,
        var ab: Int = 0,
        var hits: Int = 0,
        var walksAndHbp: Int = 0,
        var sacFlies: Int = 0,
        var rbi: Int = 0,
        var runs: Int = 0
    )

    private data class LegacyRunnerUpdate(
        val r1: Long?,
        val r2: Long?,
        val r3: Long?,
        val scoredIds: List<Long>
    )

    private data class MutablePitcherAcc(
        val playerId: Long,
        var games: Int = 0,
        var outsRecorded: Int = 0,
        var pitchCount: Int = 0,
        var hitsAllowed: Int = 0,
        var runsAllowed: Int = 0,
        var earnedRuns: Int = 0,
        var strikeouts: Int = 0,
        var walks: Int = 0,
        var hbp: Int = 0,
        var trackedPitches: Int = 0,
        var strikePitches: Int = 0,
        var battersFaced: Int = 0,
        var trackedBattersFaced: Int = 0,
        var firstPitchStrikes: Int = 0,
        var groundOuts: Int = 0,
        var flyOuts: Int = 0,
        var wildPitches: Int = 0,
        var passedBalls: Int = 0
    )

    fun calculate(
        teams: List<Team>,
        players: List<Player>,
        games: List<Game>,
        pitchRecords: List<PitchRecord>,
        filter: StatsFilterConfig,
        referenceDate: Calendar = Calendar.getInstance(),
        currentSeason: TeamSeason? = null
    ): TeamStatsSnapshot {
        val myTeam = teams.firstOrNull { it.isMyTeam }
            ?: return emptySnapshot(null, filter)

        val teamMap = teams.associateBy { it.id }
        val myPlayers = players.filter { it.teamId == myTeam.id && !it.isTemporary }
        val myPlayerMap = myPlayers.associateBy { it.id }
        val recordsByGame = pitchRecords.groupBy { it.gameId }

        val dateBounds = resolveDateBounds(filter, referenceDate, currentSeason)
        val baseFilteredGames = games
            .filter { game ->
                val involvesMyTeam = game.homeTeamId == myTeam.id || game.visitorTeamId == myTeam.id
                if (!involvesMyTeam) return@filter false
                if (!game.isFinished && game.manualStats == null) return@filter false
                if (!matchesGameType(game, filter.gameType)) return@filter false
                if (!matchesDateBounds(game.date, dateBounds.first, dateBounds.second)) return@filter false
                if (filter.tournamentName.isNotBlank() &&
                    game.tournamentName.trim() != filter.tournamentName.trim()
                ) return@filter false
                if (filter.divisionId != null && game.divisionId != filter.divisionId) return@filter false
                true
            }
            .sortedWith(compareByDescending<Game> { it.date }.thenByDescending { it.id })

        val filteredGames = filter.recentGamesLimit
            ?.takeIf { it > 0 }
            ?.let { limit ->
                baseFilteredGames
                    .filterNot { game ->
                        recordsByGame[game.id].isNullOrEmpty() &&
                            (game.manualStats?.gameCountOverride ?: 0) != 1
                    }
                    .take(limit)
            }
            ?: baseFilteredGames

        val batterAccs = mutableMapOf<Long, MutableBatterAcc>()
        val pitcherAccs = mutableMapOf<Long, MutablePitcherAcc>()
        val teamBatterAcc = MutableBatterAcc(-1L)
        val teamPitcherAcc = MutablePitcherAcc(-1L)

        fun getBatter(id: Long): MutableBatterAcc =
            batterAccs.getOrPut(id) { MutableBatterAcc(id) }

        fun getPitcher(id: Long): MutablePitcherAcc =
            pitcherAccs.getOrPut(id) { MutablePitcherAcc(id) }

        fun updateBatterTargets(playerId: Long, block: (MutableBatterAcc) -> Unit) {
            if (playerId > 0L && myPlayerMap.containsKey(playerId)) {
                block(getBatter(playerId))
            }
            block(teamBatterAcc)
        }

        fun updatePitcherTargets(playerId: Long, block: (MutablePitcherAcc) -> Unit) {
            if (playerId > 0L && myPlayerMap.containsKey(playerId)) {
                block(getPitcher(playerId))
            }
            block(teamPitcherAcc)
        }

        var totalGamesCount = 0
        var wins = 0
        var losses = 0
        var draws = 0
        var totalRunsScored = 0
        var totalRunsAllowed = 0
        val recentResults = mutableListOf<GameResultBrief>()
        val monthlyAcc = sortedMapOf<String, Triple<Int, Int, Int>>() // YYYY-MM -> (games, runsScored, runsAllowed)
        var hasScoreRecordedGame = false
        val posErrors = Array(11) { IntArray(4) } // [0]=total, [1]=throwing, [2]=fielding, [3]=runImpact
        val hasTenFielderGame = filteredGames.any { it.isTeeBall || it.isTossBall }
        val maxTrendInning = maxOf(9, filteredGames.maxOfOrNull { g ->
            recordsByGame[g.id]?.maxOfOrNull { it.inning } ?: 0
        } ?: 0).coerceAtMost(30)
        val inningArraySize = maxTrendInning + 1
        val inningAttackGames = IntArray(inningArraySize)
        val inningDefenseGames = IntArray(inningArraySize)
        val inningSumRf = DoubleArray(inningArraySize)
        val inningSumRa = DoubleArray(inningArraySize)
        val inningSumCumPitches = DoubleArray(inningArraySize)
        val inningSumBb = DoubleArray(inningArraySize)
        val orderAccs = mutableMapOf<Int, MutableOrderAcc>()

        fun getOrderAcc(order: Int): MutableOrderAcc =
            orderAccs.getOrPut(order) { MutableOrderAcc() }

        fun recordMonthly(date: String, gameCount: Int, rs: Int, ra: Int) {
            if (date.length < 7 || gameCount <= 0) return
            val ym = date.substring(0, 7)
            val prev = monthlyAcc[ym] ?: Triple(0, 0, 0)
            monthlyAcc[ym] = Triple(prev.first + gameCount, prev.second + rs, prev.third + ra)
        }

        for (game in filteredGames) {
            val gameRecords = recordsByGame[game.id].orEmpty().sortedBy { it.id }
            val myTeamIsHome = game.homeTeamId == myTeam.id
            val opponentTeamId = if (myTeamIsHome) game.visitorTeamId else game.homeTeamId
            val opponentName = teamMap[opponentTeamId]?.name ?: "相手チーム"

            if (gameRecords.isNotEmpty()) {
                // 詳細スコア記録から集計
                hasScoreRecordedGame = true
                val myAttackIsTop = !myTeamIsHome
                var myScore = 0
                var oppScore = 0
                val battersAppearedInGame = mutableSetOf<Long>()
                val pitchersAppearedInGame = mutableSetOf<Long>()
                val maxInning = gameRecords.maxOfOrNull { it.inning }?.coerceIn(0, maxTrendInning) ?: 0
                val gameInningRf = IntArray(inningArraySize)
                val gameInningRa = IntArray(inningArraySize)
                val gameInningPitches = IntArray(inningArraySize)
                val gameInningBb = IntArray(inningArraySize)
                val gameHasMyAttackInning = BooleanArray(inningArraySize)
                val gameHasMyDefenseInning = BooleanArray(inningArraySize)
                val gameBatterPa = mutableMapOf<Long, Int>()
                val gameBatterAb = mutableMapOf<Long, Int>()
                val gameBatterHits = mutableMapOf<Long, Int>()
                val playerBattingOrderInGame = mutableMapOf<Long, Int>()

                // 打席ごとのボール・ストライク・球数追跡用
                var currentAtBatKey: Triple<Int, Boolean, Long>? = null
                var currentBalls = 0
                var currentStrikes = 0
                var currentAtBatPitches = 0
                var firstPitchTrackedForAtBat = false
                var currentHalfKey: Pair<Int, Boolean>? = null
                var runner1: Long? = null
                var runner2: Long? = null
                var runner3: Long? = null
                val responsibilityTracker = PitchingResponsibilityTracker()

                for (rec in gameRecords) {
                    val isMyAttack = rec.isTop == myAttackIsTop
                    val halfKey = Pair(rec.inning, rec.isTop)
                    if (currentHalfKey != halfKey && rec.eventType != PitchRecord.EVENT_INNING_CHANGE && rec.pitchResult != "チェンジ") {
                        currentHalfKey = halfKey
                        currentAtBatKey = null
                        currentBalls = 0
                        currentStrikes = 0
                        currentAtBatPitches = 0
                        firstPitchTrackedForAtBat = false
                        runner1 = null
                        runner2 = null
                        runner3 = null
                        responsibilityTracker.reset()
                    }

                    // スコア加算
                    val runsInEvent = rec.runsScored
                    if (runsInEvent > 0) {
                        if (isMyAttack) myScore += runsInEvent else oppScore += runsInEvent
                    }
                    if (rec.inning in 1..maxInning && runsInEvent > 0) {
                        if (isMyAttack) gameInningRf[rec.inning] += runsInEvent
                        else gameInningRa[rec.inning] += runsInEvent
                    }

                    // イニングチェンジは打席カウントをリセットして集計スキップ
                    if (rec.pitchResult == "チェンジ" || rec.eventType == PitchRecord.EVENT_INNING_CHANGE) {
                        currentAtBatKey = null
                        currentBalls = 0
                        currentStrikes = 0
                        currentAtBatPitches = 0
                        firstPitchTrackedForAtBat = false
                        currentHalfKey = null
                        runner1 = null
                        runner2 = null
                        runner3 = null
                        responsibilityTracker.reset()
                        continue
                    }
                    // 選手交代は打席カウントを維持したまま集計スキップ（打席途中代打時は打者IDを引き継ぐ）
                    if (rec.pitchResult == "選手交代" || rec.eventType == PitchRecord.EVENT_SUBSTITUTION) {
                        val newBatterId = rec.subNewPlayerId
                        if (rec.subBase != null && newBatterId != null && newBatterId > 0L) {
                            val replacedId = when (rec.subBase) {
                                1 -> runner1.also { runner1 = newBatterId }
                                2 -> runner2.also { runner2 = newBatterId }
                                3 -> runner3.also { runner3 = newBatterId }
                                else -> null
                            }
                            if (!isMyAttack) {
                                responsibilityTracker.onPinchRunner(rec.subBase, newBatterId, replacedId)
                            }
                            if (isMyAttack) {
                                val inheritedOrder = rec.battingOrder?.takeIf { it > 0 }
                                    ?: replacedId?.let { playerBattingOrderInGame[it] }
                                if (inheritedOrder != null) {
                                    playerBattingOrderInGame[newBatterId] = inheritedOrder
                                }
                            }
                        }
                        val activeKey = currentAtBatKey
                        val isPinchHitterSub = rec.subBase == null &&
                            newBatterId != null &&
                            newBatterId > 0L &&
                            activeKey != null &&
                            (rec.playResultDetail == "代打" ||
                                (rec.playResultDetail !in setOf("投手交代", "守備交代", "守備変更") &&
                                    activeKey.third == rec.batterId))
                        if (isPinchHitterSub) {
                            currentAtBatKey = Triple(activeKey.first, activeKey.second, newBatterId)
                            if (!isMyAttack) {
                                responsibilityTracker.onPinchHitter(activeKey.third, newBatterId)
                            }
                            if (isMyAttack) {
                                val inheritedOrder = rec.battingOrder?.takeIf { it > 0 }
                                    ?: playerBattingOrderInGame[activeKey.third]
                                if (inheritedOrder != null) {
                                    playerBattingOrderInGame[newBatterId] = inheritedOrder
                                }
                            }
                        }
                        continue
                    }

                    // 打席トラッキング更新
                    val isRunnerEvent = rec.eventType == PitchRecord.EVENT_RUNNER ||
                        rec.pitchResult == "走塁イベント" ||
                        rec.pitchResult == "牽制"
                    val prevR1 = runner1
                    val prevR2 = runner2
                    val prevR3 = runner3
                    if (rec.runnerMovements.isNotEmpty()) {
                        var n1 = runner1
                        var n2 = runner2
                        var n3 = runner3
                        for (mv in rec.runnerMovements) {
                            when (mv.fromBase) {
                                1 -> if (n1 == mv.playerId) n1 = null
                                2 -> if (n2 == mv.playerId) n2 = null
                                3 -> if (n3 == mv.playerId) n3 = null
                            }
                        }
                        for (mv in rec.runnerMovements) {
                            if (!mv.isOut && mv.playerId > 0L) {
                                when (mv.toBase) {
                                    1 -> n1 = mv.playerId
                                    2 -> n2 = mv.playerId
                                    3 -> n3 = mv.playerId
                                }
                            }
                        }
                        runner1 = n1
                        runner2 = n2
                        runner3 = n3
                    }
                    val isPitchCountedInEvent = PlayClassification.isCountedPitch(rec)
                    val atBatKey = Triple(rec.inning, rec.isTop, rec.batterId)
                    val isContinuationFromFirstPitchRunnerEvent = !isRunnerEvent &&
                        currentAtBatKey == null &&
                        rec.pitchNumberInAtBat > 1 &&
                        currentAtBatPitches > 0
                    val isNewAtBat = !isRunnerEvent && !isContinuationFromFirstPitchRunnerEvent && (
                        rec.pitchNumberInAtBat == 1 ||
                            currentAtBatKey != atBatKey
                        )
                    if (isContinuationFromFirstPitchRunnerEvent) {
                        currentAtBatKey = atBatKey
                    } else if (isNewAtBat) {
                        currentAtBatKey = atBatKey
                        currentBalls = 0
                        currentStrikes = 0
                        currentAtBatPitches = 0
                        firstPitchTrackedForAtBat = false
                    }

                    val ballsBeforePitch = currentBalls
                    val strikesBeforePitch = currentStrikes
                    val inferredFinishDetail = PlayClassification.inferCountFinishDetail(rec, ballsBeforePitch, strikesBeforePitch)
                    val effectiveRec = if (inferredFinishDetail != null) {
                        rec.copy(
                            playResultDetail = inferredFinishDetail,
                            playResultType = if (inferredFinishDetail == "四球") "四死球" else "アウト"
                        )
                    } else {
                        rec
                    }
                    val resultType = PlayClassification.effectivePlayResultType(effectiveRec)
                    val resultDetail = effectiveRec.playResultDetail
                    val isPlateAppearanceFinish = PlayClassification.isPlateAppearance(effectiveRec)

                    val legacyScoredIds: List<Long> = if (rec.runnerMovements.isEmpty() && (isRunnerEvent || isPlateAppearanceFinish)) {
                        val legacyUpdate = resolveLegacyRunnerUpdate(
                            record = effectiveRec,
                            effType = resultType,
                            isRunnerEvent = isRunnerEvent,
                            prevR1 = prevR1,
                            prevR2 = prevR2,
                            prevR3 = prevR3
                        )
                        runner1 = legacyUpdate.r1
                        runner2 = legacyUpdate.r2
                        runner3 = legacyUpdate.r3
                        legacyUpdate.scoredIds
                    } else {
                        emptyList()
                    }

                    // 投球数・ストライク率（自チーム投手）
                    if (rec.inning in 1..maxInning) {
                        if (isMyAttack) gameHasMyAttackInning[rec.inning] = true
                        else gameHasMyDefenseInning[rec.inning] = true
                    }
                    if (!isMyAttack && isPitchCountedInEvent && rec.inning in 1..maxInning) {
                        gameInningPitches[rec.inning]++
                    }
                    if (!isMyAttack) {
                        if (rec.pitcherId > 0 && myPlayerMap.containsKey(rec.pitcherId)) {
                            pitchersAppearedInGame.add(rec.pitcherId)
                        }
                        if (isPitchCountedInEvent) {
                            val isSupplement = PlayClassification.isPitchSupplementRecord(rec)
                            if (isSupplement) {
                                updatePitcherTargets(rec.pitcherId) { pAcc ->
                                    pAcc.pitchCount++
                                }
                            } else {
                                val isStrikePitch = PlayClassification.isStrikePitchResult(rec)
                                val isFoulFlyDropErrorFirstPitch = isRunnerEvent &&
                                    rec.playResultDetail == "ファウル落球エラー" &&
                                    rec.pitchNumberInAtBat == 1
                                val countFirstPitch = PlayClassification.isEligibleFirstPitch(rec) &&
                                    !firstPitchTrackedForAtBat
                                if (countFirstPitch) {
                                    firstPitchTrackedForAtBat = true
                                    if (isFoulFlyDropErrorFirstPitch) {
                                        currentAtBatKey = atBatKey
                                    }
                                }
                                updatePitcherTargets(rec.pitcherId) { pAcc ->
                                    pAcc.pitchCount++
                                    pAcc.trackedPitches++
                                    if (isStrikePitch) {
                                        pAcc.strikePitches++
                                    }
                                    if (countFirstPitch) {
                                        pAcc.trackedBattersFaced++
                                        if (isStrikePitch) pAcc.firstPitchStrikes++
                                    }
                                }
                            }
                        }
                        val isWp = PlayClassification.isWildPitchRecord(rec)
                        val isPb = PlayClassification.isPassedBallRecord(rec)
                        if (isWp || isPb) {
                            updatePitcherTargets(rec.pitcherId) { pAcc ->
                                if (isWp) pAcc.wildPitches++
                                if (isPb) pAcc.passedBalls++
                            }
                        }
                        val responsibilityResult = responsibilityTracker.processPlay(
                            record = effectiveRec,
                            legacyScoredIds = legacyScoredIds,
                            runnersAfter = Triple(runner1, runner2, runner3)
                        )
                        for (attr in responsibilityResult.runAttributions) {
                            updatePitcherTargets(attr.pitcherId) { pAcc ->
                                pAcc.runsAllowed += attr.runsAllowed
                                pAcc.earnedRuns += attr.earnedRuns
                            }
                        }
                        if (responsibilityResult.outsAdded > 0) {
                            updatePitcherTargets(rec.pitcherId) { pAcc ->
                                pAcc.outsRecorded += responsibilityResult.outsAdded
                            }
                        }
                    }

                    // 守備位置別失策集計（自チーム守備回）
                    if (!isMyAttack) {
                        val validFielders = PlayClassification.validFielderRange(game.isTeeBall, game.isTossBall)
                        val errorFielders = buildList {
                            val ef = rec.errorFielder
                            if (ef != null && ef in validFielders) add(ef)
                            val sef = rec.secondaryErrorFielder
                            if (sef != null && sef in validFielders) add(sef)
                            if (ef == null && resultType == "エラー") {
                                val fi = rec.fielderInvolved
                                if (fi != null && fi in validFielders) add(fi)
                            }
                        }
                        if (errorFielders.isNotEmpty()) {
                            val isThrowing = rec.battedBallType == "送球" || rec.playResultDetail?.contains("送球") == true
                            val isRunImpact = rec.runsScored > 0 ||
                                rec.runnerMovements.any { it.toBase == 4 && !it.isOut && it.scoredByError }
                            for (pos in errorFielders) {
                                posErrors[pos][0]++
                                if (isThrowing) posErrors[pos][1]++ else posErrors[pos][2]++
                                if (isRunImpact) posErrors[pos][3]++
                            }
                        }
                    }

                    // 打者の投球数カウント（投球数補完レコードは次打者汚染防止のため除外）
                    if (isPitchCountedInEvent && !PlayClassification.isPitchSupplementRecord(rec)) {
                        currentAtBatPitches++
                    }

                    // 走者イベント（盗塁・得点）
                    if (isMyAttack) {
                        val recOrder = rec.battingOrder
                        if (rec.batterId > 0 && recOrder != null && recOrder > 0) {
                            playerBattingOrderInGame[rec.batterId] = recOrder
                        }
                        if (rec.runnerMovements.isNotEmpty()) {
                            for (mv in rec.runnerMovements) {
                                val isStolen = PlayClassification.isStolenBaseMovement(rec, mv)
                                val isScored = mv.toBase == 4 && !mv.isOut
                                if (isStolen || isScored) {
                                    if (mv.playerId > 0 && myPlayerMap.containsKey(mv.playerId)) {
                                        battersAppearedInGame.add(mv.playerId)
                                    }
                                    updateBatterTargets(mv.playerId) { rAcc ->
                                        if (isStolen) rAcc.stolenBases++
                                        if (isScored) rAcc.runs++
                                    }
                                }
                                if (isScored) {
                                    val runnerOrder = playerBattingOrderInGame[mv.playerId]
                                        ?: if (mv.playerId == rec.batterId) recOrder else null
                                    if (runnerOrder != null && runnerOrder > 0) {
                                        getOrderAcc(runnerOrder).runs++
                                    }
                                }
                            }
                        } else {
                            if (rec.playResultDetail in PlayClassification.STEAL_EVENT_DETAILS) {
                                if (rec.batterId > 0 && myPlayerMap.containsKey(rec.batterId)) {
                                    battersAppearedInGame.add(rec.batterId)
                                }
                                updateBatterTargets(rec.batterId) { it.stolenBases++ }
                            }
                            if (runsInEvent > 0) {
                                for (scoredId in legacyScoredIds) {
                                    if (scoredId > 0 && myPlayerMap.containsKey(scoredId)) {
                                        battersAppearedInGame.add(scoredId)
                                    }
                                    updateBatterTargets(scoredId) { it.runs++ }
                                    val runnerOrder = playerBattingOrderInGame[scoredId]
                                        ?: if (scoredId == rec.batterId) recOrder else null
                                    if (runnerOrder != null && runnerOrder > 0) {
                                        getOrderAcc(runnerOrder).runs++
                                    }
                                }
                                val unattributedRuns = (runsInEvent - legacyScoredIds.size).coerceAtLeast(0)
                                if (unattributedRuns > 0) {
                                    teamBatterAcc.runs += unattributedRuns
                                }
                            }
                        }
                    }

                    // 打席結果の確定判定
                    if (isPlateAppearanceFinish) {
                        val isHit = PlayClassification.isHit(effectiveRec)
                        val isWalk = PlayClassification.isWalk(effectiveRec)
                        val isHbp = PlayClassification.isHbp(effectiveRec)
                        val isInterference = PlayClassification.isInterference(effectiveRec)
                        val isStrikeout = PlayClassification.isStrikeout(effectiveRec)
                        val isSacHit = PlayClassification.isSacHit(effectiveRec)
                        val isSacFly = PlayClassification.isSacFly(effectiveRec)
                        val isRisp = prevR2 != null || prevR3 != null || isRunnerInScoringPosition(rec.runnerStatusBefore)

                        if (isMyAttack) {
                            val isRegisteredBatter = rec.batterId > 0 && myPlayerMap.containsKey(rec.batterId)
                            if (isRegisteredBatter) {
                                battersAppearedInGame.add(rec.batterId)
                                gameBatterPa[rec.batterId] = (gameBatterPa[rec.batterId] ?: 0) + 1
                            }
                            val isHr = resultDetail == "本塁打" || resultDetail == "ランニング本塁打"
                            val needsHrRunFallback = isHr &&
                                rec.runnerMovements.none { it.playerId == rec.batterId && it.toBase == 4 } &&
                                rec.batterId !in legacyScoredIds &&
                                !(rec.runnerMovements.isEmpty() && runsInEvent > 0)
                            val ballType = if (!isWalk && !isHbp && !isStrikeout && !isInterference) {
                                resolveBattedBallType(effectiveRec)
                            } else null

                            updateBatterTargets(rec.batterId) { bAcc ->
                                bAcc.pa++
                                if (currentAtBatPitches > 0) {
                                    bAcc.trackedPitchesSeen += currentAtBatPitches
                                    bAcc.trackedPaForPitches++
                                }
                                bAcc.rbi += rec.rbi
                                if (needsHrRunFallback) {
                                    bAcc.runs++
                                }

                                when {
                                    isWalk -> bAcc.walks++
                                    isHbp -> bAcc.hbp++
                                    isInterference -> Unit
                                    isSacHit -> bAcc.sacHits++
                                    isSacFly -> bAcc.sacFlies++
                                    else -> {
                                        bAcc.ab++
                                        if (isRisp) bAcc.rispAb++
                                        if (rec.pitchNumberInAtBat == 1) bAcc.firstPitchAb++
                                        if (strikesBeforePitch >= 2) bAcc.twoStrikeAb++

                                        if (isHit) {
                                            bAcc.hits++
                                            if (isRisp) bAcc.rispHits++
                                            if (rec.pitchNumberInAtBat == 1) bAcc.firstPitchHits++
                                            if (strikesBeforePitch >= 2) bAcc.twoStrikeHits++
                                            when (resultDetail) {
                                                "二塁打", "エンタイトル二塁打" -> bAcc.doubles++
                                                "三塁打" -> bAcc.triples++
                                                "本塁打", "ランニング本塁打" -> bAcc.homeRuns++
                                                else -> bAcc.singles++
                                            }
                                            when (rec.hitLocation) {
                                                PitchRecord.HIT_LOC_OVER -> bAcc.hitOverCount++
                                                PitchRecord.HIT_LOC_GAP -> bAcc.hitGapCount++
                                                PitchRecord.HIT_LOC_FRONT -> bAcc.hitFrontCount++
                                            }
                                            if (rec.isBuntHit) bAcc.buntHitCount++
                                        }
                                        if (isStrikeout) {
                                            bAcc.strikeouts++
                                            if (resultDetail == "空振り三振" ||
                                                (resultDetail == "三振" && rec.pitchSubType == PitchRecord.PITCH_SUB_SWING)
                                            ) {
                                                bAcc.swingingStrikeouts++
                                            } else if (resultDetail == "見逃し三振" ||
                                                (resultDetail == "三振" && rec.pitchSubType == PitchRecord.PITCH_SUB_CALLED)
                                            ) {
                                                bAcc.calledStrikeouts++
                                            }
                                        }
                                    }
                                }

                                // 打球種別・打球方向（インプレイ打球のみ対象）
                                if (!isWalk && !isHbp && !isStrikeout && !isInterference) {
                                    when (ballType) {
                                        "ゴロ" -> bAcc.groundBalls++
                                        "フライ" -> bAcc.flyBalls++
                                        "ライナー" -> bAcc.lineDrives++
                                    }
                                    when (rec.fielderInvolved) {
                                        5, 6, 7 -> bAcc.leftDirection++
                                        1, 2, 8, 10 -> bAcc.centerDirection++
                                        3, 4, 9 -> bAcc.rightDirection++
                                    }
                                }
                            }
                            if (isRegisteredBatter && !isWalk && !isHbp && !isInterference && !isSacHit && !isSacFly) {
                                gameBatterAb[rec.batterId] = (gameBatterAb[rec.batterId] ?: 0) + 1
                                if (isHit) {
                                    gameBatterHits[rec.batterId] = (gameBatterHits[rec.batterId] ?: 0) + 1
                                }
                            }
                        }

                        // 打順別（1番〜最大出場打順）集計（自チーム攻撃回）
                        val bo = rec.battingOrder
                        if (isMyAttack && bo != null && bo > 0) {
                            val oAcc = getOrderAcc(bo)
                            oAcc.pa++
                            oAcc.rbi += rec.rbi
                            if ((resultDetail == "本塁打" || resultDetail == "ランニング本塁打") &&
                                rec.runnerMovements.none { it.playerId == rec.batterId && it.toBase == 4 } &&
                                rec.batterId !in legacyScoredIds &&
                                !(rec.runnerMovements.isEmpty() && runsInEvent > 0)
                            ) {
                                oAcc.runs++
                            }
                            when {
                                isWalk || isHbp -> oAcc.walksAndHbp++
                                isInterference || isSacHit -> Unit
                                isSacFly -> oAcc.sacFlies++
                                else -> {
                                    oAcc.ab++
                                    if (isHit) oAcc.hits++
                                }
                            }
                        }

                        if (!isMyAttack && (isWalk || isHbp) && rec.inning in 1..maxInning) {
                            gameInningBb[rec.inning]++
                        }
                        if (!isMyAttack) {
                            val battedBallOutType = if (resultType == "アウト" && !isStrikeout) {
                                resolveBattedBallType(effectiveRec)
                            } else null
                            updatePitcherTargets(rec.pitcherId) { pAcc ->
                                pAcc.battersFaced++
                                if (isHit) pAcc.hitsAllowed++
                                if (isWalk) pAcc.walks++
                                if (isHbp) pAcc.hbp++
                                if (isStrikeout) pAcc.strikeouts++
                                when (battedBallOutType) {
                                    "ゴロ" -> pAcc.groundOuts++
                                    "フライ", "ライナー" -> pAcc.flyOuts++
                                }
                            }
                        }

                        currentAtBatKey = null
                        currentBalls = 0
                        currentStrikes = 0
                        currentAtBatPitches = 0
                        firstPitchTrackedForAtBat = false
                    } else {
                        // カウント進行
                        if (rec.pitchResult == "ボール") {
                            currentBalls = (currentBalls + 1).coerceAtMost(3)
                        } else if (rec.pitchResult == "ストライク") {
                            currentStrikes = (currentStrikes + 1).coerceAtMost(2)
                        } else if (rec.pitchResult == "ファウル" && currentStrikes < 2) {
                            currentStrikes++
                        }
                    }
                }

                var cumPitchesInGame = 0
                for (inn in 1..maxInning) {
                    if (gameHasMyAttackInning[inn]) {
                        inningAttackGames[inn]++
                        inningSumRf[inn] += gameInningRf[inn]
                    }
                    if (gameHasMyDefenseInning[inn]) {
                        cumPitchesInGame += gameInningPitches[inn]
                        inningDefenseGames[inn]++
                        inningSumRa[inn] += gameInningRa[inn]
                        inningSumCumPitches[inn] += cumPitchesInGame
                        inningSumBb[inn] += gameInningBb[inn]
                    }
                }

                val gameBatterIds = gameBatterPa.keys + gameBatterAb.keys
                for (pid in gameBatterIds) {
                    val paInGame = gameBatterPa[pid] ?: 0
                    val abInGame = gameBatterAb[pid] ?: 0
                    if (paInGame > 0 || abInGame > 0) {
                        getBatter(pid).recentGames.add(
                            RecentBatterGameBrief(
                                gameId = game.id,
                                date = game.date,
                                ab = abInGame,
                                hits = gameBatterHits[pid] ?: 0
                            )
                        )
                    }
                }

                for (pid in battersAppearedInGame) getBatter(pid).games++
                for (pid in pitchersAppearedInGame) getPitcher(pid).games++

                totalGamesCount++
                totalRunsScored += myScore
                totalRunsAllowed += oppScore
                recordMonthly(game.date, 1, myScore, oppScore)
                val outcome = when {
                    myScore > oppScore -> {
                        wins++
                        GameOutcome.WIN
                    }
                    myScore < oppScore -> {
                        losses++
                        GameOutcome.LOSS
                    }
                    game.endReason == "抽選勝ち" -> {
                        wins++
                        GameOutcome.WIN
                    }
                    game.endReason == "抽選負け" -> {
                        losses++
                        GameOutcome.LOSS
                    }
                    else -> {
                        draws++
                        GameOutcome.DRAW
                    }
                }
                recentResults.add(
                    GameResultBrief(
                        gameId = game.id,
                        date = game.date,
                        opponentName = opponentName,
                        myScore = myScore,
                        opponentScore = oppScore,
                        outcome = outcome,
                        isManual = false
                    )
                )
            } else if (game.manualStats != null) {
                // 簡易マニュアル登録／CSV取り込みデータから加算
                val manual = game.manualStats
                val gamesToAdd = manual.gameCountOverride.coerceAtLeast(0)
                totalGamesCount += gamesToAdd
                if (gamesToAdd > 0) {
                    totalRunsScored += manual.myTeamScore
                    totalRunsAllowed += manual.opponentScore
                }
                if (gamesToAdd == 1) {
                    recordMonthly(game.date, 1, manual.myTeamScore, manual.opponentScore)
                }

                val hasOverride = manual.winsOverride != null || manual.lossesOverride != null || manual.drawsOverride != null
                if (hasOverride) {
                    val rawW = (manual.winsOverride ?: 0).coerceAtLeast(0)
                    val rawL = (manual.lossesOverride ?: 0).coerceAtLeast(0)
                    val rawD = (manual.drawsOverride ?: 0).coerceAtLeast(0)
                    val normW = rawW.coerceAtMost(gamesToAdd)
                    val normL = rawL.coerceAtMost((gamesToAdd - normW).coerceAtLeast(0))
                    val normD = rawD.coerceAtMost((gamesToAdd - normW - normL).coerceAtLeast(0))
                    val remaining = (gamesToAdd - normW - normL - normD).coerceAtLeast(0)
                    wins += normW
                    losses += normL
                    draws += normD + remaining
                    if (gamesToAdd == 1) {
                        val outcome = when {
                            normW == 1 -> GameOutcome.WIN
                            normL == 1 -> GameOutcome.LOSS
                            else -> GameOutcome.DRAW
                        }
                        recentResults.add(
                            GameResultBrief(
                                gameId = game.id,
                                date = game.date,
                                opponentName = opponentName,
                                myScore = manual.myTeamScore,
                                opponentScore = manual.opponentScore,
                                outcome = outcome,
                                isManual = true
                            )
                        )
                    }
                } else if (gamesToAdd == 1) {
                    val outcome = when {
                        manual.myTeamScore > manual.opponentScore -> {
                            wins++
                            GameOutcome.WIN
                        }
                        manual.myTeamScore < manual.opponentScore -> {
                            losses++
                            GameOutcome.LOSS
                        }
                        game.endReason == "抽選勝ち" -> {
                            wins++
                            GameOutcome.WIN
                        }
                        game.endReason == "抽選負け" -> {
                            losses++
                            GameOutcome.LOSS
                        }
                        else -> {
                            draws++
                            GameOutcome.DRAW
                        }
                    }
                    recentResults.add(
                        GameResultBrief(
                            gameId = game.id,
                            date = game.date,
                            opponentName = opponentName,
                            myScore = manual.myTeamScore,
                            opponentScore = manual.opponentScore,
                            outcome = outcome,
                            isManual = true
                        )
                    )
                }

                for (line in manual.batterLines) {
                    updateBatterTargets(line.playerId) { bAcc ->
                        bAcc.games += line.gamesPlayed
                        bAcc.pa += line.pa
                        bAcc.ab += line.ab
                        bAcc.hits += line.hits
                        bAcc.singles += line.singles
                        bAcc.doubles += line.doubles
                        bAcc.triples += line.triples
                        bAcc.homeRuns += line.homeRuns
                        bAcc.walks += line.walks
                        bAcc.hbp += line.hbp
                        bAcc.strikeouts += line.strikeouts
                        bAcc.runs += line.runs
                        bAcc.rbi += line.rbi
                        bAcc.stolenBases += line.stolenBases
                        bAcc.sacHits += line.sacHits
                        bAcc.sacFlies += line.sacFlies
                    }
                    if (gamesToAdd == 1 && (line.pa > 0 || line.ab > 0) && myPlayerMap.containsKey(line.playerId)) {
                        getBatter(line.playerId).recentGames.add(
                            RecentBatterGameBrief(
                                gameId = game.id,
                                date = game.date,
                                ab = line.ab,
                                hits = line.hits
                            )
                        )
                    }
                }

                for (line in manual.pitcherLines) {
                    val estimatedBf = (line.outsRecorded + line.hitsAllowed + line.walks + line.hbp).coerceAtLeast(0)
                    updatePitcherTargets(line.playerId) { pAcc ->
                        pAcc.games += line.gamesPitched
                        pAcc.outsRecorded += line.outsRecorded
                        pAcc.pitchCount += line.pitchCount
                        pAcc.hitsAllowed += line.hitsAllowed
                        pAcc.runsAllowed += line.runsAllowed
                        pAcc.earnedRuns += line.earnedRuns ?: line.runsAllowed
                        pAcc.strikeouts += line.strikeouts
                        pAcc.walks += line.walks
                        pAcc.hbp += line.hbp
                        pAcc.battersFaced += estimatedBf
                    }
                }
            }
        }

        val refDay = (referenceDate.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val sevenDaysStart = (refDay.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, -6)
        }
        val pitcherLast7Days = mutableMapOf<Long, Int>()
        val pitcherLastApp = mutableMapOf<Long, Pair<String, Int>>()
        val allFinishedMyGames = games
            .filter { (it.homeTeamId == myTeam.id || it.visitorTeamId == myTeam.id) && (it.isFinished || it.manualStats != null) }
            .sortedWith(compareByDescending<Game> { it.date }.thenByDescending { it.id })

        for (game in allFinishedMyGames) {
            val gRecords = recordsByGame[game.id].orEmpty()
            val perPitcherPitches = mutableMapOf<Long, Int>()
            if (gRecords.isNotEmpty()) {
                val myAttackIsTop = game.homeTeamId != myTeam.id
                for (rec in gRecords) {
                    val isMyAttack = rec.isTop == myAttackIsTop
                    if (!isMyAttack && rec.pitcherId > 0 && myPlayerMap.containsKey(rec.pitcherId) &&
                        PlayClassification.isCountedPitch(rec)
                    ) {
                        perPitcherPitches[rec.pitcherId] = (perPitcherPitches[rec.pitcherId] ?: 0) + 1
                    }
                }
            } else if (game.manualStats != null && game.manualStats.gameCountOverride <= 1) {
                for (line in game.manualStats.pitcherLines) {
                    if (myPlayerMap.containsKey(line.playerId) && line.pitchCount > 0) {
                        perPitcherPitches[line.playerId] = (perPitcherPitches[line.playerId] ?: 0) + line.pitchCount
                    }
                }
            }
            if (perPitcherPitches.isEmpty()) continue
            val gCal = parseDateYmd(game.date, refDay.timeZone)
            val inLast7Days = gCal != null && !gCal.before(sevenDaysStart) && !gCal.after(refDay)
            for ((pid, pitches) in perPitcherPitches) {
                if (pitches <= 0) continue
                if (!pitcherLastApp.containsKey(pid) && (gCal == null || !gCal.after(refDay))) {
                    pitcherLastApp[pid] = game.date to pitches
                }
                if (inLast7Days) {
                    pitcherLast7Days[pid] = (pitcherLast7Days[pid] ?: 0) + pitches
                }
            }
        }

        val batterStatsList = batterAccs.values
            .filter { it.pa > 0 || it.games > 0 || it.runs > 0 || it.stolenBases > 0 }
            .map { acc ->
                val p = myPlayerMap[acc.playerId]
                BatterStats(
                    playerId = acc.playerId,
                    playerName = p?.name ?: "不明",
                    uniformNumber = p?.defaultUniformNumber ?: Player.UNIFORM_NUMBER_NONE,
                    games = acc.games,
                    pa = acc.pa,
                    ab = acc.ab,
                    hits = acc.hits,
                    singles = acc.singles,
                    doubles = acc.doubles,
                    triples = acc.triples,
                    homeRuns = acc.homeRuns,
                    walks = acc.walks,
                    hbp = acc.hbp,
                    strikeouts = acc.strikeouts,
                    runs = acc.runs,
                    rbi = acc.rbi,
                    stolenBases = acc.stolenBases,
                    sacHits = acc.sacHits,
                    sacFlies = acc.sacFlies,
                    rispAb = acc.rispAb,
                    rispHits = acc.rispHits,
                    trackedPitchesSeen = acc.trackedPitchesSeen,
                    trackedPaForPitches = acc.trackedPaForPitches,
                    firstPitchAb = acc.firstPitchAb,
                    firstPitchHits = acc.firstPitchHits,
                    twoStrikeAb = acc.twoStrikeAb,
                    twoStrikeHits = acc.twoStrikeHits,
                    groundBalls = acc.groundBalls,
                    flyBalls = acc.flyBalls,
                    lineDrives = acc.lineDrives,
                    leftDirection = acc.leftDirection,
                    centerDirection = acc.centerDirection,
                    rightDirection = acc.rightDirection,
                    swingingStrikeouts = acc.swingingStrikeouts,
                    calledStrikeouts = acc.calledStrikeouts,
                    hitOverCount = acc.hitOverCount,
                    hitGapCount = acc.hitGapCount,
                    hitFrontCount = acc.hitFrontCount,
                    buntHitCount = acc.buntHitCount,
                    recentGames = acc.recentGames
                        .sortedWith(compareBy<RecentBatterGameBrief> { it.date }.thenBy { it.gameId })
                        .takeLast(5)
                )
            }
            .sortedByDescending { it.pa }

        val pitcherStatsList = pitcherAccs.values
            .filter { it.outsRecorded > 0 || it.pitchCount > 0 || it.games > 0 }
            .map { acc ->
                val p = myPlayerMap[acc.playerId]
                val lastApp = pitcherLastApp[acc.playerId]
                PitcherStats(
                    playerId = acc.playerId,
                    playerName = p?.name ?: "不明",
                    uniformNumber = p?.defaultUniformNumber ?: Player.UNIFORM_NUMBER_NONE,
                    games = acc.games,
                    outsRecorded = acc.outsRecorded,
                    pitchCount = acc.pitchCount,
                    hitsAllowed = acc.hitsAllowed,
                    runsAllowed = acc.runsAllowed,
                    earnedRuns = acc.earnedRuns,
                    strikeouts = acc.strikeouts,
                    walks = acc.walks,
                    hbp = acc.hbp,
                    baseInnings = filter.baseInnings,
                    eraRunBasis = filter.eraRunBasis,
                    trackedPitches = acc.trackedPitches,
                    strikePitches = acc.strikePitches,
                    battersFaced = acc.battersFaced,
                    trackedBattersFaced = acc.trackedBattersFaced,
                    firstPitchStrikes = acc.firstPitchStrikes,
                    groundOuts = acc.groundOuts,
                    flyOuts = acc.flyOuts,
                    wildPitches = acc.wildPitches,
                    passedBalls = acc.passedBalls,
                    last7DaysPitches = pitcherLast7Days[acc.playerId] ?: 0,
                    lastAppearanceDate = lastApp?.first,
                    lastAppearancePitches = lastApp?.second ?: 0
                )
            }
            .sortedByDescending { it.outsRecorded }

        val teamBatting = BatterStats(
            playerId = -1L,
            playerName = myTeam.name,
            uniformNumber = Player.UNIFORM_NUMBER_NONE,
            games = totalGamesCount,
            pa = teamBatterAcc.pa,
            ab = teamBatterAcc.ab,
            hits = teamBatterAcc.hits,
            singles = teamBatterAcc.singles,
            doubles = teamBatterAcc.doubles,
            triples = teamBatterAcc.triples,
            homeRuns = teamBatterAcc.homeRuns,
            walks = teamBatterAcc.walks,
            hbp = teamBatterAcc.hbp,
            strikeouts = teamBatterAcc.strikeouts,
            runs = teamBatterAcc.runs,
            rbi = teamBatterAcc.rbi,
            stolenBases = teamBatterAcc.stolenBases,
            sacHits = teamBatterAcc.sacHits,
            sacFlies = teamBatterAcc.sacFlies,
            rispAb = teamBatterAcc.rispAb,
            rispHits = teamBatterAcc.rispHits,
            trackedPitchesSeen = teamBatterAcc.trackedPitchesSeen,
            trackedPaForPitches = teamBatterAcc.trackedPaForPitches,
            firstPitchAb = teamBatterAcc.firstPitchAb,
            firstPitchHits = teamBatterAcc.firstPitchHits,
            twoStrikeAb = teamBatterAcc.twoStrikeAb,
            twoStrikeHits = teamBatterAcc.twoStrikeHits,
            groundBalls = teamBatterAcc.groundBalls,
            flyBalls = teamBatterAcc.flyBalls,
            lineDrives = teamBatterAcc.lineDrives,
            leftDirection = teamBatterAcc.leftDirection,
            centerDirection = teamBatterAcc.centerDirection,
            rightDirection = teamBatterAcc.rightDirection,
            swingingStrikeouts = teamBatterAcc.swingingStrikeouts,
            calledStrikeouts = teamBatterAcc.calledStrikeouts,
            hitOverCount = teamBatterAcc.hitOverCount,
            hitGapCount = teamBatterAcc.hitGapCount,
            hitFrontCount = teamBatterAcc.hitFrontCount,
            buntHitCount = teamBatterAcc.buntHitCount
        )

        val teamPitching = PitcherStats(
            playerId = -1L,
            playerName = myTeam.name,
            uniformNumber = Player.UNIFORM_NUMBER_NONE,
            games = totalGamesCount,
            outsRecorded = teamPitcherAcc.outsRecorded,
            pitchCount = teamPitcherAcc.pitchCount,
            hitsAllowed = teamPitcherAcc.hitsAllowed,
            runsAllowed = teamPitcherAcc.runsAllowed,
            earnedRuns = teamPitcherAcc.earnedRuns,
            strikeouts = teamPitcherAcc.strikeouts,
            walks = teamPitcherAcc.walks,
            hbp = teamPitcherAcc.hbp,
            baseInnings = filter.baseInnings,
            eraRunBasis = filter.eraRunBasis,
            trackedPitches = teamPitcherAcc.trackedPitches,
            strikePitches = teamPitcherAcc.strikePitches,
            battersFaced = teamPitcherAcc.battersFaced,
            trackedBattersFaced = teamPitcherAcc.trackedBattersFaced,
            firstPitchStrikes = teamPitcherAcc.firstPitchStrikes,
            groundOuts = teamPitcherAcc.groundOuts,
            flyOuts = teamPitcherAcc.flyOuts,
            wildPitches = teamPitcherAcc.wildPitches,
            passedBalls = teamPitcherAcc.passedBalls
        )

        val opponentRecords = recentResults
            .groupBy { it.opponentName.ifBlank { "相手チーム" } }
            .map { (oppName, matches) ->
                OpponentRecordSummary(
                    opponentName = oppName,
                    games = matches.size,
                    wins = matches.count { it.outcome == GameOutcome.WIN },
                    losses = matches.count { it.outcome == GameOutcome.LOSS },
                    draws = matches.count { it.outcome == GameOutcome.DRAW },
                    runsScored = matches.sumOf { it.myScore },
                    runsAllowed = matches.sumOf { it.opponentScore },
                    matchResults = matches
                )
            }
            .sortedWith(
                compareByDescending<OpponentRecordSummary> { it.games }
                    .thenByDescending { it.winPct ?: -1.0 }
                    .thenBy { it.opponentName }
            )

        val defenseErrorsByPosition = if (hasScoreRecordedGame) {
            PlayClassification.validFielderRange(isTeeBall = hasTenFielderGame, isTossBall = false).map { pos ->
                PositionErrorStat(
                    position = pos,
                    totalErrors = posErrors[pos][0],
                    throwingErrors = posErrors[pos][1],
                    fieldingErrors = posErrors[pos][2],
                    runImpactErrors = posErrors[pos][3]
                )
            }
        } else {
            emptyList()
        }

        val inningTrends = (1..maxTrendInning).mapNotNull { inn ->
            val atk = inningAttackGames[inn]
            val def = inningDefenseGames[inn]
            val samples = maxOf(atk, def)
            if (samples <= 0) null
            else InningTrendPoint(
                inning = inn,
                sampleGames = samples,
                avgRunsScored = if (atk > 0) inningSumRf[inn] / atk else 0.0,
                avgRunsAllowed = if (def > 0) inningSumRa[inn] / def else 0.0,
                avgCumulativePitches = if (def > 0) inningSumCumPitches[inn] / def else 0.0,
                avgWalksAllowed = if (def > 0) inningSumBb[inn] / def else 0.0
            )
        }

        val battingOrderStats = if (orderAccs.values.any { it.pa > 0 }) {
            val maxOrder = maxOf(9, orderAccs.keys.maxOrNull() ?: 9)
            (1..maxOrder).map { bo ->
                val acc = orderAccs[bo]
                BattingOrderStat(
                    battingOrder = bo,
                    pa = acc?.pa ?: 0,
                    ab = acc?.ab ?: 0,
                    hits = acc?.hits ?: 0,
                    walksAndHbp = acc?.walksAndHbp ?: 0,
                    sacFlies = acc?.sacFlies ?: 0,
                    rbi = acc?.rbi ?: 0,
                    runs = acc?.runs ?: 0
                )
            }
        } else {
            emptyList()
        }

        return TeamStatsSnapshot(
            myTeam = myTeam,
            filteredGameCount = totalGamesCount,
            record = TeamRecordSummary(
                games = totalGamesCount,
                wins = wins,
                losses = losses,
                draws = draws,
                runsScored = totalRunsScored,
                runsAllowed = totalRunsAllowed,
                recentGames = recentResults.take(5)
            ),
            teamBatting = teamBatting,
            teamPitching = teamPitching,
            batters = batterStatsList,
            pitchers = pitcherStatsList,
            monthlyScores = monthlyAcc.map { (ym, v) ->
                MonthlyScorePoint(ym, v.first, v.second, v.third)
            }.takeLast(8),
            opponentRecords = opponentRecords,
            defenseErrorsByPosition = defenseErrorsByPosition,
            inningTrends = inningTrends,
            battingOrderStats = battingOrderStats
        )
    }

    private fun emptySnapshot(myTeam: Team?, filter: StatsFilterConfig): TeamStatsSnapshot {
        val name = myTeam?.name ?: ""
        return TeamStatsSnapshot(
            myTeam = myTeam,
            filteredGameCount = 0,
            record = TeamRecordSummary(),
            teamBatting = BatterStats(-1L, name, Player.UNIFORM_NUMBER_NONE),
            teamPitching = PitcherStats(
                playerId = -1L,
                playerName = name,
                uniformNumber = Player.UNIFORM_NUMBER_NONE,
                baseInnings = filter.baseInnings,
                eraRunBasis = filter.eraRunBasis
            ),
            batters = emptyList(),
            pitchers = emptyList()
        )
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
        val month = ref.get(Calendar.MONTH) + 1 // 1..12
        return when (filter.period) {
            StatsPeriodFilter.THIS_FISCAL_YEAR -> {
                SeasonLogic.resolveFiscalYearDateBounds(currentSeason, ref)
            }
            StatsPeriodFilter.ALL -> null to null
            StatsPeriodFilter.THIS_YEAR -> {
                String.format(Locale.US, "%04d-01-01", year) to
                    String.format(Locale.US, "%04d-12-31", year)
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

    private fun matchesDateBounds(date: String, start: String?, end: String?): Boolean {
        return SeasonLogic.isDateInBounds(date, start, end)
    }

    private fun isRunnerInScoringPosition(runnerStatusBefore: String): Boolean {
        if (runnerStatusBefore.length < 3) return false
        return runnerStatusBefore[1] == '1' || runnerStatusBefore[2] == '1'
    }

    private fun resolveLegacyRunnerUpdate(
        record: PitchRecord,
        effType: String?,
        isRunnerEvent: Boolean,
        prevR1: Long?,
        prevR2: Long?,
        prevR3: Long?
    ): LegacyRunnerUpdate {
        val status = record.runnerStatusAfter
        val a1 = status.getOrNull(0) == '1'
        val a2 = status.getOrNull(1) == '1'
        val a3 = status.getOrNull(2) == '1'

        if (isRunnerEvent) {
            val targetId = record.batterId.takeIf { it > 0L }
            val n3 = if (a3) {
                when {
                    prevR3 != null && prevR3 != targetId -> prevR3
                    prevR2 != null && (prevR2 == targetId || !a2) -> prevR2
                    prevR1 != null && prevR1 == targetId -> prevR1
                    else -> targetId
                }
            } else null
            val n2 = if (a2) {
                when {
                    prevR2 != null && prevR2 != targetId -> prevR2
                    prevR1 != null && (prevR1 == targetId || !a1) -> prevR1
                    else -> targetId
                }
            } else null
            val n1 = if (a1) {
                prevR1 ?: targetId
            } else null
            val scored = if (record.runsScored > 0) {
                listOfNotNull(prevR3, prevR2, prevR1)
                    .filter { it != n1 && it != n2 && it != n3 }
                    .take(record.runsScored)
            } else {
                emptyList()
            }
            return LegacyRunnerUpdate(n1, n2, n3, scored)
        }

        val batterId = record.batterId.takeIf { it > 0L }
        val detail = record.playResultDetail
        val isWalkLike = PlayClassification.isWalkOrHbp(record) ||
            detail == "振り逃げ(セーフ)" ||
            detail == "振り逃げ"
        if (isWalkLike && status.length < 3) {
            return when {
                prevR1 == null -> LegacyRunnerUpdate(batterId, prevR2, prevR3, emptyList())
                prevR2 == null -> LegacyRunnerUpdate(batterId, prevR1, prevR3, emptyList())
                prevR3 == null -> LegacyRunnerUpdate(batterId, prevR1, prevR2, emptyList())
                else -> LegacyRunnerUpdate(batterId, prevR1, prevR2, listOfNotNull(prevR3))
            }
        }

        val n1 = if (a1) {
            if (effType == "アウト" && prevR1 != null) prevR1 else batterId
        } else null
        val n2 = if (a2) {
            when {
                detail == "二塁打" || detail == "エンタイトル二塁打" -> batterId
                prevR1 != null && prevR1 != n1 -> prevR1
                prevR2 != null -> prevR2
                else -> batterId
            }
        } else null
        val n3 = if (a3) {
            when {
                detail == "三塁打" -> batterId
                prevR2 != null && prevR2 != n2 -> prevR2
                prevR1 != null && prevR1 != n1 && prevR1 != n2 -> prevR1
                prevR3 != null -> prevR3
                else -> batterId
            }
        } else null

        val scored = if (record.runsScored > 0) {
            val isHr = detail == "本塁打" || detail == "ランニング本塁打"
            listOfNotNull(prevR3, prevR2, prevR1, if (isHr) batterId else null)
                .filter { it != n1 && it != n2 && it != n3 }
                .take(record.runsScored)
        } else {
            emptyList()
        }
        return LegacyRunnerUpdate(n1, n2, n3, scored)
    }

    private fun resolveBattedBallType(rec: PitchRecord): String? {
        if (!rec.battedBallType.isNullOrBlank()) return rec.battedBallType
        return when (rec.playResultDetail) {
            "ゴロ", "併殺打", "三重殺" -> "ゴロ"
            "フライ", "ファウルフライ", "インフィールドフライ", "犠飛" -> "フライ"
            "ライナー" -> "ライナー"
            else -> null
        }
    }

    private fun parseDateYmd(dateStr: String, timeZone: java.util.TimeZone): Calendar? {
        if (dateStr.length != 10 || dateStr[4] != '-' || dateStr[7] != '-') return null
        val y = dateStr.substring(0, 4).toIntOrNull() ?: return null
        val m = dateStr.substring(5, 7).toIntOrNull() ?: return null
        val d = dateStr.substring(8, 10).toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return Calendar.getInstance(timeZone).apply {
            isLenient = false
            set(y, m - 1, d, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
            runCatching { time }.getOrNull() ?: return null
        }
    }
}

object StatsFormatter {
    fun rate3(value: Double?): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "-"
        val formatted = String.format(Locale.US, "%.3f", value)
        val normalized = if (formatted == "-0.000") "0.000" else formatted
        return if (normalized.startsWith("0.")) normalized.substring(1) else normalized
    }

    fun decimal2(value: Double?): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "-"
        return String.format(Locale.US, "%.2f", value)
    }

    fun decimal1(value: Double?): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "-"
        return String.format(Locale.US, "%.1f", value)
    }

    fun percent1(value: Double?): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "-"
        return String.format(Locale.US, "%.1f%%", value * 100.0)
    }
}
