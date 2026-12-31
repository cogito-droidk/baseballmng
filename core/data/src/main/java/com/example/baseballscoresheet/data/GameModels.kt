package com.example.baseballscoresheet.data

import kotlinx.serialization.Serializable

@Serializable
data class ManualBatterLine(
    val playerId: Long,
    val gamesPlayed: Int = 1,
    val pa: Int = 0,          // 打席
    val walks: Int = 0,       // 四球
    val hbp: Int = 0,         // 死球
    val singles: Int = 0,     // 単打
    val doubles: Int = 0,     // 二塁打
    val triples: Int = 0,     // 三塁打
    val homeRuns: Int = 0,    // 本塁打
    val strikeouts: Int = 0,  // 三振
    val rbi: Int = 0,         // 打点
    val runs: Int = 0,        // 得点
    val stolenBases: Int = 0, // 盗塁
    val sacHits: Int = 0,     // 犠打（任意）
    val sacFlies: Int = 0     // 犠飛（任意）
) {
    val ab: Int
        get() = (pa - walks - hbp - sacHits - sacFlies).coerceAtLeast(0)
    val hits: Int
        get() = singles + doubles + triples + homeRuns
    val minimumRequiredPa: Int
        get() = walks + hbp + sacHits + sacFlies + hits
    val isPaConsistent: Boolean
        get() = pa >= minimumRequiredPa
    val totalBases: Int
        get() = singles + doubles * 2 + triples * 3 + homeRuns * 4
}

@Serializable
data class ManualPitcherLine(
    val playerId: Long,
    val gamesPitched: Int = 1,
    val outsRecorded: Int = 0,   // 投球回をアウト数で保持（例: 5回1/3 = 16）
    val pitchCount: Int = 0,     // 投球数（負担管理用）
    val hitsAllowed: Int = 0,    // 被安打
    val runsAllowed: Int = 0,    // 失点
    val earnedRuns: Int? = null, // 自責点（任意、未設定時は失点ベース）
    val strikeouts: Int = 0,     // 奪三振
    val walks: Int = 0,          // 与四球
    val hbp: Int = 0             // 与死球
)

@Serializable
data class ManualGameStats(
    val myTeamScore: Int = 0,
    val opponentScore: Int = 0,
    val batterLines: List<ManualBatterLine> = emptyList(),
    val pitcherLines: List<ManualPitcherLine> = emptyList(),
    val sourceLabel: String = "manual", // "manual" / "csv_import"
    val gameCountOverride: Int = 1,     // 通算CSV取り込み時の試合数（通常1）
    val winsOverride: Int? = null,
    val lossesOverride: Int? = null,
    val drawsOverride: Int? = null
)

@Serializable
data class Game(
    val id: Long,
    val date: String, // "YYYY-MM-DD"
    val homeTeamId: Long,
    val visitorTeamId: Long,
    val location: String,
    val memo: String,
    val isFinished: Boolean = false,
    val startTime: String = "",
    val isTeeBall: Boolean = false,
    val isTossBall: Boolean = false,
    val tournamentName: String = "",
    val endTime: String = "",
    val weather: String = "",
    val plateUmpire: String = "",
    val baseUmpires: String = "",
    val lineUmpire: String = "",
    val managerName: String = "",
    val announcerName: String = "",
    val scorerName: String = "",
    val manualStats: ManualGameStats? = null,
    val seasonId: Long? = null, // 紐づく自チーム年度ID
    val divisionId: Long? = null, // 紐づく自チーム部門ID（null = 全体・未設定）
    val endReason: String = "", // 試合終了種別（""=通常終了, "サヨナラ", "点差コールド", "降雨コールド", "時間切れ", "引き分け", "抽選勝ち", "抽選負け"）
    val scheduledEndTime: String = "", // タイマー用の終了予定時刻（endTimeは実際の試合終了時刻）
    val maxInnings: Int = 7, // 規定イニング数
    val durationMinutes: Int = 90, // 試合制限時間（分）
    val noNewInningMinutes: Int? = null, // 新イニング突入不可ライン（開始からの経過分・任意）
    val changeRule5RunsEnabled: Boolean = false, // 5点交代ルール有効フラグ（後方互換用）
    val changeRuleRunsLimit: Int? = null, // 任意得点交代ルール（null/0=なし, 1..20）
    val batterAroundChangeEnabled: Boolean = false, // 打者一巡で攻守交代ルール有効フラグ
    val pitchLimitWarning: Int = 60, // 投手警告球数
    val pitchLimitMax: Int = 70, // 投手上限球数
    val battingOrderRule: TournamentBattingOrderRule = TournamentBattingOrderRule.STANDARD, // 打順ルール（通常 / DH制 / 全員打ち）
    val tieBreakerDefault: TournamentTieBreakerDefault = TournamentTieBreakerDefault.NONE, // タイブレーク既定方式
    val mercyRules: List<MercyRuleCondition> = emptyList() // 点差コールド規定（#129）
) {
    val effectiveChangeRuleRunsLimit: Int?
        get() = changeRuleRunsLimit?.takeIf { it > 0 } ?: if (changeRule5RunsEnabled) 5 else null

    /**
     * スコアシート（1球記録）として管理する試合かどうか。
     * CSV取り込みや簡易試合登録など、成績集計用の manualStats レコードは false。
     */
    val isScoreSheetGame: Boolean
        get() = manualStats == null

    companion object {
        val END_REASON_OPTIONS: List<Pair<String, String>> = listOf(
            "" to "通常終了",
            GameOutcomeLogic.REASON_WALKOFF to GameOutcomeLogic.REASON_WALKOFF,
            GameOutcomeLogic.REASON_CALLED_SCORE to GameOutcomeLogic.REASON_CALLED_SCORE,
            GameOutcomeLogic.REASON_CALLED_RAIN to GameOutcomeLogic.REASON_CALLED_RAIN,
            GameOutcomeLogic.REASON_TIME_UP to GameOutcomeLogic.REASON_TIME_UP,
            GameOutcomeLogic.REASON_DRAW to GameOutcomeLogic.REASON_DRAW,
            GameOutcomeLogic.REASON_LOTTERY_WIN to GameOutcomeLogic.REASON_LOTTERY_WIN,
            GameOutcomeLogic.REASON_LOTTERY_LOSS to GameOutcomeLogic.REASON_LOTTERY_LOSS
        )
    }
}

@Serializable
data class GameLineup(
    val gameId: Long,
    val playerId: Long,
    val teamId: Long,
    val battingOrder: Int, // 1..9, 控え・守備専任は 0
    val position: String, // "ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード", "ショート", "レフト", "センター", "ライト", "ＤＨ", "控え"
    val isStarter: Boolean,
    val uniformNumber: Int? = null, // 試合当時の背番号スナップショット（未設定時は選手マスタへフォールバック）
    val isDefenseOnly: Boolean = false, // 助っ人守備（守備専任・打席なし）（#127）
    val guestDisplayName: String = "" // 例: "母（助っ人）", "コーチ（助っ人）"（#127）
)

@Serializable
data class RunnerMovement(
    val playerId: Long,
    val fromBase: Int, // 0=打者(本塁), 1=1塁, 2=2塁, 3=3塁
    val toBase: Int,   // 0=アウト/変化なし, 1=1塁, 2=2塁, 3=3塁, 4=本塁(生還)
    val isOut: Boolean = false,
    val outCount: Int? = null, // 1, 2, 3
    val cause: String = "",    // 例: "S", "WP", "PB", "BK", "E", "FC", "TO", "CS", "DP", "TB" 等
    val scoredByError: Boolean = false, // 安打＋追加エラー時のエラー生還（非自責）フラグ
    val isTieBreakerRunner: Boolean = false // タイブレーク自動配置走者フラグ（非自責点管理用・後方互換デフォルトfalse）
)

@Serializable
data class PitchRecord(
    val id: Long,
    val gameId: Long,
    val inning: Int,
    val isTop: Boolean, // 先攻(Visitor)の攻撃中はtrue、後攻(Home)の攻撃中はfalse
    val batterId: Long,
    val pitcherId: Long,
    val pitchNumberInAtBat: Int, // この打席の何球目か (1, 2, 3...)
    val pitchResult: String, // "ボール", "ストライク", "ファウル", "インプレイ", "走塁イベント", "チェンジ", "選手交代"
    val playResultType: String? = null, // "安打", "アウト", "四死球", "エラー", "野選", "その他"
    val playResultDetail: String? = null, // "単打", "二塁打", "三塁打", "本塁打", "ゴロ", "フライ", "ライナー", "三振", "空振り三振", "見逃し三振", "四球", "死球", "エラー", "野選", "犠打", "犠飛", "併殺打" 等
    val fielderInvolved: Int? = null, // 1(投手)〜9(右翼手)
    val outsBefore: Int = 0,
    val rbi: Int = 0,
    val runsScored: Int = 0,

    val runnerStatusBefore: String, // "000" 〜 "111" (1塁、2塁、3塁の順)
    val runnerStatusAfter: String,
    val playSequence: String? = null, // 送球経路（例: "6-4-3", "2-5-1-6"）
    val runnerOutSequence: String? = null, // ヒット等で先行走者を刺した場合の守備繋ぎ（例: "9-5", "8-2"）
    val outsRecorded: Int? = null, // このプレイで記録された実アウト数（既存データ互換のためnullable）

    // 拡張フィールド（後方互換のためデフォルト値あり）
    val eventType: String? = null, // "PITCH", "AT_BAT", "RUNNER", "SUBSTITUTION", "INNING_CHANGE"
    val battingOrder: Int? = null, // プレイ時の打順 (1..N)
    val pitchSubType: String? = null, // "SWING"(空振り), "CALLED"(見逃し)
    val runnerMovements: List<RunnerMovement> = emptyList(),
    val isPitchCounted: Boolean = true, // 投球数にカウントするか
    val subBase: Int? = null, // 代走時の塁番号 (1..3)
    val subNewPlayerId: Long? = null, // 代走等の新選手ID
    val errorFielder: Int? = null, // 失策を記録した野手番号 (1..9)
    val secondaryErrorFielder: Int? = null, // 連続エラー時の2人目の野手番号 (1..9)
    val battedBallType: String? = null, // 打球種別（"ゴロ", "フライ", "ライナー", "送球" 等）
    val hitLocation: String? = null, // 安打落下位置（"OVER"=上点, "FRONT"=下点, "LINE"=横点, "GAP"=中間）
    val isBuntHit: Boolean = false, // バントヒットフラグ
    val isEarnedRun: Boolean = true, // 自責点フラグ（false=非自責点）
    val isPending: Boolean = false, // あとで確認（保留）フラグ
    val memo: String = "", // プレイごとのコメント・メモ
    val isOverCountContinue: Boolean = false // 審判カウント誤りで3S/4Bでも続行した投球
) {
    companion object {
        const val EVENT_PITCH = "PITCH"
        const val EVENT_AT_BAT = "AT_BAT"
        const val EVENT_RUNNER = "RUNNER"
        const val EVENT_SUBSTITUTION = "SUBSTITUTION"
        const val EVENT_INNING_CHANGE = "INNING_CHANGE"

        const val PITCH_SUB_SWING = "SWING"
        const val PITCH_SUB_CALLED = "CALLED"
        const val PITCH_SUB_BUNT_SWING = "BUNT_SWING"
        const val PITCH_SUB_BUNT_FOUL = "BUNT_FOUL"

        const val HIT_LOC_OVER = "OVER"
        const val HIT_LOC_FRONT = "FRONT"
        const val HIT_LOC_LINE = "LINE"
        const val HIT_LOC_GAP = "GAP"
    }
}

@Serializable
data class GameSubstitution(
    val id: Long,
    val gameId: Long,
    val inning: Int,
    val isTop: Boolean,
    val teamId: Long,
    val battingOrder: Int, // 1..9 (0=控え等)
    val outPlayerId: Long,
    val inPlayerId: Long,
    val type: String, // "代打", "代走", "守備交代", "投手交代"
    val oldPosition: String = "",
    val newPosition: String = ""
)

@Serializable
data class LineupPlan(
    val id: Long,
    val teamId: Long,
    val date: String,       // "YYYY-MM-DD"
    val title: String,      // タイトル・メモ（一意識別に使う）
    val createdAt: Long,    // 作成日時 (epoch ms)
    val subNotes: String = "", // 途中交代メモ（自由テキスト）
    val isTeeBall: Boolean = false, // Tボール (10人制・外野4人)
    val isTossBall: Boolean = false, // トスボール (10人制・中セン)
    val useDH: Boolean = false, // DH制（指名打者）
    val seasonId: Long? = null, // 紐づく自チーム年度ID
    val plannedInnings: Int? = null, // 想定イニング数（未設定時はアプリ設定の基本イニング数）
    val divisionId: Long? = null // 紐づく自チーム部門ID（null = 全体・未設定）
)

@Serializable
data class GameExportData(
    val game: Game,
    val homeTeam: Team,
    val visitorTeam: Team,
    val homePlayers: List<Player>,
    val visitorPlayers: List<Player>,
    val lineups: List<GameLineup>,
    val pitchRecords: List<PitchRecord>,
    val substitutions: List<GameSubstitution> = emptyList()
)

@Serializable
data class GamePreset(
    val id: Long,
    val name: String,
    val durationMinutes: Int,
    val pitchLimit1: Int, // 警告球数
    val pitchLimit2: Int, // 上限球数
    val maxInnings: Int = 7, // 追加：最大イニング数
    val changeRuleText: String = "", // 追加：攻守交代ルールテキスト
    val isSystemPreset: Boolean = false
)
