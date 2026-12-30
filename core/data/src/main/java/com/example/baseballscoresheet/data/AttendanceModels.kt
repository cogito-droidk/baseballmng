package com.example.baseballscoresheet.data

import kotlinx.serialization.Serializable

@Serializable
enum class AttendanceStatus(val label: String) {
    PRESENT("参加"),
    ABSENT("欠席"),
    UNDECIDED("未定")
}

@Serializable
data class AttendanceRecord(
    val id: Long,
    val teamId: Long,
    val seasonId: Long? = null,
    val divisionIds: List<Long> = emptyList(), // 空 = チーム全体
    val date: String, // "YYYY-MM-DD"
    val title: String = "", // 例: "市民大会 1回戦", "午前練習"
    val playerStatuses: Map<Long, AttendanceStatus> = emptyMap(),
    val playerNotes: Map<Long, String> = emptyMap(),
    val coachStatuses: Map<Long, AttendanceStatus> = emptyMap(),
    val coachNotes: Map<Long, String> = emptyMap(),
    val guestPlayerNames: List<String> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
enum class AttendanceImportAliasTargetType {
    PLAYER,
    COACH,
    GUEST
}

@Serializable
data class AttendanceImportAlias(
    val teamId: Long,
    val normalizedSourceName: String,
    val targetType: AttendanceImportAliasTargetType,
    val targetId: Long? = null,
    val guestName: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)
