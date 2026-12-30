@file:Suppress("MatchingDeclarationName")
package com.example.baseballscoresheet.data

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

