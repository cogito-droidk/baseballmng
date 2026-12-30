package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.stats.TournamentBoard
import kotlinx.serialization.Serializable

@Serializable
enum class BackupCategory(val label: String, val description: String) {
    TEAM_ROSTER("チーム・選手・指導者名簿", "自チーム・相手チーム・年度・部門・選手・指導者"),
    ATTENDANCE("出欠管理", "イベントごとの出欠・メモ・体験生"),
    DISPATCH("配車管理", "車両マスタ・年度別車両・配車計画"),
    PRACTICE("練習メニュー・テンプレート", "練習計画・プリセット・ローテーション種目・スピードガン・走塁記録"),
    DRILL_NOTES("指導・ドリルノート", "練習メモ・動画リンク（添付画像は別端末へ引き継がれません）"),
    LINEUP_PLANS("スタメン検討プラン", "打順・守備・交代プラン"),
    GAMES_AND_STATS("試合記録・スコア・成績", "試合・スコアブック・投球記録・チーム/個人成績・大会表"),
    UMPIRE("審判・カウント履歴", "進行中のカウント・審判履歴"),
    SETTINGS("アプリ設定", "テーマ・記号・登録済み球場/大会名")
}

@Serializable
data class AppBackupData(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val includedCategories: List<String>? = null, // null = 全カテゴリ（旧バックアップ互換）
    val appSettings: AppSettings = AppSettings(),
    val teams: List<Team> = emptyList(),
    val players: List<Player> = emptyList(),
    val coaches: List<Coach> = emptyList(),
    val games: List<Game> = emptyList(),
    val lineups: List<GameLineup> = emptyList(),
    val planLineups: List<GameLineup>? = null,
    val pitchRecords: List<PitchRecord> = emptyList(),
    val substitutions: List<GameSubstitution> = emptyList(),
    val lineupPlans: List<LineupPlan> = emptyList(),
    val presets: List<GamePreset> = emptyList(),
    val practicePlans: List<PracticePlan> = emptyList(),
    val practicePresets: List<PracticePreset> = emptyList(),
    val rotationStationTemplates: List<RotationStationTemplate> = emptyList(),
    val drillNotes: List<DrillNote> = emptyList(),
    val umpireState: UmpireSavedState? = null,
    val umpireHistories: List<UmpireGameHistory> = emptyList(),
    val teamSeasons: List<TeamSeason> = emptyList(),
    val seasonPlayers: List<SeasonPlayer> = emptyList(),
    val seasonCoaches: List<SeasonCoach> = emptyList(),
    val teamDivisions: List<TeamDivision> = emptyList(),
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    val attendanceImportAliases: List<AttendanceImportAlias> = emptyList(),
    val teamVehicles: List<TeamVehicle> = emptyList(),
    val seasonVehicles: List<SeasonVehicle> = emptyList(),
    val dispatchPlans: List<DispatchPlan> = emptyList(),
    val tournamentBoards: List<TournamentBoard>? = null,
    val practiceToolsData: PracticeToolsData? = null
) {
    fun resolvedCategories(): Set<BackupCategory> {
        val raw = includedCategories ?: return BackupCategory.entries.toSet()
        return BackupCategory.entries.filter { it.name in raw }.toSet()
    }

    val isPartialBackup: Boolean
        get() = includedCategories != null && resolvedCategories().size < BackupCategory.entries.size

    companion object {
        const val CURRENT_FORMAT_VERSION = 1
    }
}
