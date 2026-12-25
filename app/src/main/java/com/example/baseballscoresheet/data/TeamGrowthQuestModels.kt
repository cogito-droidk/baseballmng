package com.example.baseballscoresheet.data

import kotlin.math.roundToInt

/**
 * 栄冠ナイン風の5角形チーム戦力パラメータ（各軸 0..99）。
 */
data class TeamPowerRadar(
    val batting: Int,
    val pitching: Int,
    val running: Int,
    val defense: Int,
    val obp: Int
) {
    val axisLabels: List<String>
        get() = listOf("打撃", "投手", "走塁", "守備", "出塁")

    val axisValues: List<Int>
        get() = listOf(
            batting.coerceIn(0, 99),
            pitching.coerceIn(0, 99),
            running.coerceIn(0, 99),
            defense.coerceIn(0, 99),
            obp.coerceIn(0, 99)
        )

    val axisGrades: List<AbilityGrade>
        get() = axisValues.map { AbilityGrade.fromScore(it) }

    val overallScore: Int
        get() = (axisValues.sum() / 5.0)
            .roundToInt()
            .coerceIn(0, 99)

    val overallGrade: AbilityGrade
        get() = AbilityGrade.fromScore(overallScore)
}

/**
 * 月別の累積チーム成長推移ポイント。
 */
data class TeamGrowthPeriodPoint(
    val periodKey: String,
    val periodLabel: String,
    val games: Int,
    val wins: Int,
    val losses: Int,
    val draws: Int,
    val winPct: Double?,
    val power: TeamPowerRadar
)

/**
 * チーム成長年表ピンの種別。
 */
enum class TimelineMilestoneKind {
    FIRST_WIN,
    WIN_STREAK,
    TOURNAMENT_HIGHLIGHT,
    FIRST_HR,
    FIRST_HIT,
    TEAM_MILESTONE
}

/**
 * チーム成長年表の自動抽出ピン。
 */
data class TeamTimelineMilestone(
    val id: String,
    val date: String,
    val title: String,
    val subtitle: String,
    val kind: TimelineMilestoneKind,
    val badgeEmoji: String
)

/**
 * チーム協力クエスト（シーズンミッション）の1項目。
 */
data class TeamCoopQuest(
    val id: String,
    val title: String,
    val description: String,
    val currentValue: Int,
    val targetValue: Int,
    val defaultTargetValue: Int,
    val unit: String,
    val isCustomTarget: Boolean
) {
    val isCompleted: Boolean
        get() = targetValue > 0 && currentValue >= targetValue

    val progressRatio: Float
        get() = if (targetValue > 0) (currentValue.toFloat() / targetValue).coerceIn(0f, 1f) else 0f

    val remaining: Int
        get() = (targetValue - currentValue).coerceAtLeast(0)
}

/**
 * チーム成長年表＆協力クエストタブの表示用サマリー。
 */
data class TeamGrowthSummary(
    val teamTitle: String,
    val teamTitleDescription: String,
    val currentPower: TeamPowerRadar,
    val growthTimeline: List<TeamGrowthPeriodPoint>,
    val milestones: List<TeamTimelineMilestone>,
    val quests: List<TeamCoopQuest>
)

/**
 * 協力クエストの固定ID定義。
 */
object TeamQuestIds {
    const val TEAM_HITS = "team_hits"
    const val TEAM_SB = "team_sb"
    const val TEAM_WALKS = "team_walks"
    const val TEAM_GAMES = "team_games"
    const val TEAM_RUNS = "team_runs"
    const val TEAM_SO = "team_so"
}
