package com.example.baseballscoresheet

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Home : NavKey
@Serializable data object ScoreMode : NavKey
@Serializable data object TeamManager : NavKey
@Serializable data class PlayerManager(val teamId: Long) : NavKey
@Serializable data object GameSetup : NavKey
@Serializable data class ScoreEntry(val gameId: Long) : NavKey
@Serializable data class FastTranscribe(val gameId: Long) : NavKey
@Serializable data class GameDetail(val gameId: Long, val fromGameFinished: Boolean = false) : NavKey
@Serializable data object LineupPlanList : NavKey          // プラン一覧
@Serializable data class LineupSimulator(val planId: Long, val teamId: Long) : NavKey  // planIdとteamId受け取り
@Serializable data class PositionEdit(val gameId: Long, val isTop: Boolean) : NavKey
@Serializable data class UmpireMode(val defaultMuted: Boolean = true) : NavKey
@Serializable data object PracticePlanList : NavKey
@Serializable data object PracticeAnalytics : NavKey
@Serializable data class PracticePlanEdit(
    val planId: Long = 0L,
    val teamId: Long = 0L,
    val isCopy: Boolean = false,
    val isReadOnly: Boolean = false
) : NavKey
@Serializable data object AttendanceList : NavKey
@Serializable data class AttendanceEdit(val recordId: Long = 0L, val teamId: Long = 0L, val isCopy: Boolean = false) : NavKey
@Serializable data object DispatchPlanList : NavKey
@Serializable data class DispatchPlanEdit(val planId: Long = 0L, val teamId: Long = 0L, val isCopy: Boolean = false) : NavKey
@Serializable data object VehicleManager : NavKey
@Serializable data object DrillNoteList : NavKey
@Serializable data class DrillNoteDetail(val noteId: Long) : NavKey
@Serializable data class DrillNoteEdit(val noteId: Long = 0L) : NavKey
@Serializable data object Settings : NavKey
@Serializable data object TeamStats : NavKey
@Serializable data class ManualGameEntry(val editGameId: Long = 0L) : NavKey
@Serializable data object StatsImport : NavKey
@Serializable data object RuleGuide : NavKey
@Serializable data class ScoreTraining(val scenarioId: String) : NavKey
@Serializable data class PracticeToolsHub(val initialTab: Int = 0) : NavKey
@Serializable data class TeamBalancer(val initialAttendanceId: Long = 0L) : NavKey
@Serializable data class PitcherRelay(val teamId: Long = 0L) : NavKey
