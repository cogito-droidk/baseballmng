package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.ScorebookSymbols

/**
 * 試合の打撃結果カテゴリ（UI入力用）
 */
enum class PlayCategory {
    HIT,
    OUT,
    WALK_OTHER
}

/**
 * チーム単位の集計成績（スコアボードおよび別表用）
 */
data class TeamBoxStats(
    val runs: Int = 0,
    val atBats: Int = 0,
    val hits: Int = 0,
    val rbi: Int = 0,
    val errors: Int = 0, // このチームが守備時に記録した失策数
    val walks: Int = 0, // 四球＋死球
    val strikeouts: Int = 0,
    val sacrifices: Int = 0, // 犠打＋犠飛
    val stolenBases: Int = 0,
    val leftOnBase: Int = 0,
    val doublePlays: Int = 0
)

/**
 * 個人打撃成績
 */
data class BatterGameStats(
    val playerId: Long,
    val plateAppearances: Int = 0,
    val atBats: Int = 0,
    val hits: Int = 0,
    val doubles: Int = 0,
    val triples: Int = 0,
    val homeRuns: Int = 0,
    val rbi: Int = 0,
    val runs: Int = 0,
    val walks: Int = 0,
    val strikeouts: Int = 0,
    val sacrifices: Int = 0,
    val stolenBases: Int = 0,
    val sacrificeBunts: Int = 0,
    val sacrificeFlies: Int = 0,
    val leftOnBase: Int = 0,
    val hbp: Int = 0
) {
    val totalBases: Int
        get() = (hits - doubles - triples - homeRuns).coerceAtLeast(0) + doubles * 2 + triples * 3 + homeRuns * 4

    val battingAverage: String
        get() = if (atBats > 0) String.format(java.util.Locale.US, "%.3f", hits.toDouble() / atBats) else ".000"

    val onBasePercentage: String
        get() {
            val obpDenom = atBats + walks + hbp + sacrificeFlies
            return if (obpDenom > 0) String.format(java.util.Locale.US, "%.3f", (hits + walks + hbp).toDouble() / obpDenom) else ".000"
        }
}

/**
 * 個人投手成績
 */
data class PitcherGameStats(
    val playerId: Long,
    val pitchCount: Int = 0,
    val strikes: Int = 0,
    val balls: Int = 0,
    val outsRecorded: Int = 0,
    val hitsAllowed: Int = 0,
    val walksAllowed: Int = 0,
    val strikeouts: Int = 0,
    val runsAllowed: Int = 0,
    val wildPitches: Int = 0,
    val balks: Int = 0,
    val earnedRuns: Int = 0,
    val hbpAllowed: Int = 0
) {
    val inningsPitchedDisplay: String
        get() {
            val full = outsRecorded / 3
            val rem = outsRecorded % 3
            return if (rem == 0) "$full" else "$full.$rem"
        }
}

/**
 * 試合のライブ状態（リプレイ結果の単一真実ソース）
 */
data class LiveGameState(
    val inning: Int = 1,
    val isTop: Boolean = true,
    val outs: Int = 0,
    val balls: Int = 0,
    val strikes: Int = 0,
    val runner1: Long? = null,
    val runner2: Long? = null,
    val runner3: Long? = null,
    val visitorBatterIndex: Int = 0,
    val homeBatterIndex: Int = 0,
    val visitorInningScores: List<Int> = emptyList(),
    val homeInningScores: List<Int> = emptyList(),
    val visitorBattedInnings: Set<Int> = emptySet(),
    val homeBattedInnings: Set<Int> = emptySet(),
    val visitorTeamStats: TeamBoxStats = TeamBoxStats(),
    val homeTeamStats: TeamBoxStats = TeamBoxStats(),
    val batterStatsMap: Map<Long, BatterGameStats> = emptyMap(),
    val pitcherStatsMap: Map<Long, PitcherGameStats> = emptyMap(),
    val currentAtBatPitchCount: Int = 0,
    val currentInningBatterCount: Int = 1,
    val overCountPitchesInAtBat: Int = 0
) {
    val visitorTotalRuns: Int get() = visitorTeamStats.runs
    val homeTotalRuns: Int get() = homeTeamStats.runs
}

/**
 * スコアシート1マス（1打席分）の描画データ
 */
data class ScoreSheetCell(
    val column: Int,
    val battingOrder: Int,
    val inning: Int,
    val batterId: Long,
    val pitchSymbols: List<String> = emptyList(),
    val dest1Cause: String? = null,
    val dest1IsHit: Boolean = false,
    val dest1IsWalk: Boolean = false,
    val dest1IsError: Boolean = false,
    val dest2Cause: String? = null,
    val dest2IsHit: Boolean = false,
    val dest3Cause: String? = null,
    val dest3IsHit: Boolean = false,
    val destHCause: String? = null,
    val destHIsHit: Boolean = false,
    val isOut: Boolean = false,
    val outText: String? = null,
    val outCount: Int? = null,
    val isLeftOnBase: Boolean = false,
    val scored: Boolean = false,
    val isSubstitutionBoundary: Boolean = false, // この打席から選手交代が入ったか
    val cumulativePitchCount: Int? = null,       // この打席終了時点のイニング内累計球数
    val isInningEnd: Boolean = false,            // 3アウト目（イニング終了 // 描画対象）
    val isDoublePlayPart: Boolean = false,       // 併殺対象マス
    val isTriplePlayPart: Boolean = false,       // 三重殺対象マス
    val isDoubleStealPart: Boolean = false,      // 重盗対象マス
    val doublePlayGroupId: Int? = null,          // 併殺・三重殺のイベント識別子
    val doubleStealGroupId: Int? = null,         // 重盗のイベント識別子
    val isRunningHomeRun: Boolean = false,       // ランニング本塁打フラグ
    val isEarnedRun: Boolean = true,             // 自責点（●）か非自責点（○）か
    val hitBases: Int = 0,                       // 安打の塁数（1〜4）
    val isInfieldHit: Boolean = false,           // 内野安打（丸囲み対象）
    val hitLocation: String? = null,             // 打球落下位置（OVER/FRONT/LINE/GAP）
    val outOnBase: Int? = null,                  // 走塁死が起きた塁（2, 3, 4）
    val pitcherChangeLabel: String? = null,      // 投手交代時の横波線ラベル
    val defenseChangeLabel: String? = null,      // 守備交代時の横波線ラベル（投手以外）
    val battingSubLabel: String? = null,         // 代打・代走の縦波線ラベル
    val isPending: Boolean = false               // あとで確認（保留）フラグ
)

/**
 * スコアシートの1打順行（途中交代を含め複数選手保持）
 */
data class ScoreSheetRow(
    val battingOrder: Int,
    val players: List<ScoreSheetRowPlayer>,
    val stats: BatterGameStats, // 行の合計（または主出場選手＋交代選手の合算）
    val putOuts: Int = 0,       // 刺殺
    val assists: Int = 0,       // 補殺
    val fieldingErrors: Int = 0 // 失策
)

data class FieldingSummary(val putOuts: Int = 0, val assists: Int = 0, val errors: Int = 0)

data class ScoreSheetRowPlayer(
    val playerId: Long,
    val name: String,
    val uniformNumberDisplay: String,
    val positionShort: String,
    val isStarter: Boolean
)

/**
 * 各イニング列の下部集計（安・四・失・得点/累計・投球数/累計）
 */
data class InningColumnStats(
    val hits: Int = 0,
    val walks: Int = 0,
    val errors: Int = 0,
    val runs: Int = 0,
    val cumulativeRuns: Int = 0,
    val pitches: Int = 0,
    val cumulativePitches: Int = 0
)

/**
 * スコアシート描画用の完全構造化モデル
 */
data class ScoreSheetModel(
    val isTop: Boolean,
    val game: Game,
    val visitorTeamName: String,
    val visitorTeamAbbr: String,
    val homeTeamName: String,
    val homeTeamAbbr: String,
    val battingTeamName: String,
    val maxInning: Int,
    val maxColumn: Int,
    val currentInning: Int,
    val currentIsTop: Boolean,
    val colToInning: Map<Int, Int>,
    val visitorInningScores: List<Int>,
    val homeInningScores: List<Int>,
    val visitorBattedInnings: Set<Int>,
    val homeBattedInnings: Set<Int>,
    val visitorTeamStats: TeamBoxStats,
    val homeTeamStats: TeamBoxStats,
    val rows: List<ScoreSheetRow>,
    val cells: Map<Pair<Int, Int>, ScoreSheetCell>, // (col, battingOrder) -> Cell
    val opponentPitchers: List<Pair<Player, PitcherGameStats>>,
    val inningColumnStats: Map<Int, InningColumnStats> = emptyMap(),
    val symbols: ScorebookSymbols = ScorebookSymbols()
)
