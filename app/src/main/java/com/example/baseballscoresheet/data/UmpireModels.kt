package com.example.baseballscoresheet.data

import kotlinx.serialization.Serializable

@Serializable
data class PitcherStateSerializable(
    val uniformNumber: String = "",
    val pitchCount: Int = 0
)

@Serializable
data class SnapshotSerializable(
    val strikes: Int,
    val balls: Int,
    val outs: Int,
    val batterNumber: Int,
    val isTopInning: Boolean,
    val isHomeBattingFirst: Boolean,
    val visitorPitchers: List<PitcherStateSerializable>,
    val visitorCurrentPitcherIndex: Int,
    val homePitchers: List<PitcherStateSerializable>,
    val homeCurrentPitcherIndex: Int,
    val visitorInningScores: List<Int>,
    val homeInningScores: List<Int>,
    val inning: Int,
    val isVibrationEnabled: Boolean,
    val changeRuleText: String,
    val maxInningReached: Int = 1,
    val maxIsTopReached: Boolean = true
)

@Serializable
data class UmpireSavedState(
    val strikes: Int,
    val balls: Int,
    val outs: Int,
    val batterNumber: Int,
    val isTopInning: Boolean,
    val isHomeBattingFirst: Boolean,
    val visitorPitchers: List<PitcherStateSerializable>,
    val visitorCurrentPitcherIndex: Int,
    val homePitchers: List<PitcherStateSerializable>,
    val homeCurrentPitcherIndex: Int,
    val visitorInningScores: List<Int>,
    val homeInningScores: List<Int>,
    val inning: Int,
    val isVibrationEnabled: Boolean,
    val changeRuleText: String,

    // 設定項目
    val isMuted: Boolean,
    val pitchLimit1: Int,
    val pitchLimit2: Int,
    val maxInnings: Int,
    val durationMinutes: Int,
    val startTimeHour: Int?,
    val startTimeMinute: Int?,
    val isLocked: Boolean,

    // 履歴（Undo用）
    val history: List<SnapshotSerializable>,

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
