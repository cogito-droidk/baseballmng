package com.example.baseballscoresheet.data

import kotlinx.serialization.Serializable

@Serializable
data class PitcherStateSerializable(
    val uniformNumber: String = "",
    val pitchCount: Int = 0
)

@Serializable
data class SnapshotSerializable(
    val strikes: Int = 0,
    val balls: Int = 0,
    val outs: Int = 0,
    val batterNumber: Int = 1,
    val isTopInning: Boolean = true,
    val isHomeBattingFirst: Boolean = false,
    val visitorPitchers: List<PitcherStateSerializable> = emptyList(),
    val visitorCurrentPitcherIndex: Int = 0,
    val homePitchers: List<PitcherStateSerializable> = emptyList(),
    val homeCurrentPitcherIndex: Int = 0,
    val visitorInningScores: List<Int> = emptyList(),
    val homeInningScores: List<Int> = emptyList(),
    val inning: Int = 1,
    val isVibrationEnabled: Boolean = true,
    val changeRuleText: String = "",
    val maxInningReached: Int = 1,
    val maxIsTopReached: Boolean = true,
    val quickMemos: List<GameQuickMemo>? = null
)

@Serializable
data class UmpireSavedState(
    val strikes: Int = 0,
    val balls: Int = 0,
    val outs: Int = 0,
    val batterNumber: Int = 1,
    val isTopInning: Boolean = true,
    val isHomeBattingFirst: Boolean = false,
    val visitorPitchers: List<PitcherStateSerializable> = emptyList(),
    val visitorCurrentPitcherIndex: Int = 0,
    val homePitchers: List<PitcherStateSerializable> = emptyList(),
    val homeCurrentPitcherIndex: Int = 0,
    val visitorInningScores: List<Int> = emptyList(),
    val homeInningScores: List<Int> = emptyList(),
    val inning: Int = 1,
    val isVibrationEnabled: Boolean = true,
    val changeRuleText: String = "",

    // 設定項目
    val isMuted: Boolean = true,
    val pitchLimit1: Int = 60,
    val pitchLimit2: Int = 70,
    val maxInnings: Int = 7,
    val durationMinutes: Int = 90,
    val startTimeHour: Int? = null,
    val startTimeMinute: Int? = null,
    val isLocked: Boolean = false,

    // 履歴（Undo用）
    val history: List<SnapshotSerializable> = emptyList(),

    val maxInningReached: Int = 1,
    val maxIsTopReached: Boolean = true,
    val homeTeamName: String = "",
    val visitorTeamName: String = "",
    val quickMemos: List<GameQuickMemo> = emptyList(),
    val isSimpleScoreMode: Boolean = false
)

@Serializable
data class GameQuickMemo(
    val id: Long,
    val inning: Int,
    val isTopInning: Boolean,
    val tag: String, // 例: "好プレー", "課題", "走塁", "守備", "打撃", "声出し", "その他"
    val playerId: Long? = null,
    val playerName: String = "", // 選手削除・年度切替時も崩れないようスナップショット保存
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class UmpireGameHistory(
    val id: Long,
    val recordedAt: Long,
    val title: String = "",
    val memo: String = "",
    val isMuted: Boolean = true,
    val isHomeBattingFirst: Boolean = false,
    val inning: Int = 1,
    val isTopInning: Boolean = true,
    val maxInningReached: Int = 1,
    val maxIsTopReached: Boolean = true,
    val maxInnings: Int = 7,
    val visitorInningScores: List<Int> = emptyList(),
    val homeInningScores: List<Int> = emptyList(),
    val visitorPitchers: List<PitcherStateSerializable> = emptyList(),
    val homePitchers: List<PitcherStateSerializable> = emptyList(),
    val startTimeHour: Int? = null,
    val startTimeMinute: Int? = null,
    val durationMinutes: Int = 90,
    val changeRuleText: String = "",
    val homeTeamName: String = "",
    val visitorTeamName: String = "",
    val savedState: UmpireSavedState? = null,
    val quickMemos: List<GameQuickMemo> = emptyList()
)

/**
 * 審判モードの試合履歴から、チーム成績集計用の簡易試合レコード（ManualGameStats付きGame）を生成する。
 */
fun buildManualGameFromUmpireHistory(
    history: UmpireGameHistory,
    myTeamId: Long,
    opponentTeamId: Long,
    seasonId: Long?,
    gameId: Long = System.currentTimeMillis()
): Game {
    val dateStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        .format(java.util.Date(history.recordedAt))
    val myScore = history.homeInningScores.sum()
    val oppScore = history.visitorInningScores.sum()
    val visitorId = if (history.isHomeBattingFirst) myTeamId else opponentTeamId
    val homeId = if (history.isHomeBattingFirst) opponentTeamId else myTeamId
    val startTimeStr = if (history.startTimeHour != null && history.startTimeMinute != null) {
        String.format(java.util.Locale.US, "%02d:%02d", history.startTimeHour, history.startTimeMinute)
    } else {
        ""
    }
    val memoParts = buildList {
        if (history.memo.isNotBlank()) add(history.memo.trim())
        if (history.quickMemos.isNotEmpty()) {
            val summary = history.quickMemos.joinToString("\n") { m ->
                val half = if (m.isTopInning) "表" else "裏"
                val player = m.playerName.takeIf { it.isNotBlank() }?.let { " [$it]" } ?: ""
                val note = m.note.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
                "・${m.inning}回$half ${m.tag}$player$note"
            }
            add("【振り返りメモ】\n$summary")
        }
    }
    return Game(
        id = gameId,
        date = dateStr,
        homeTeamId = homeId,
        visitorTeamId = visitorId,
        location = "",
        memo = memoParts.joinToString("\n\n"),
        isFinished = true,
        startTime = startTimeStr,
        tournamentName = history.title.trim(),
        seasonId = seasonId,
        maxInnings = history.maxInnings,
        durationMinutes = history.durationMinutes,
        manualStats = ManualGameStats(
            myTeamScore = myScore,
            opponentScore = oppScore,
            sourceLabel = "umpire_history"
        )
    )
}
