package com.example.baseballscoresheet.data

import kotlinx.serialization.Serializable

@Serializable
data class DriverCandidate(
    val coachId: Long? = null, // 既存 Coach との紐づけ（最新 Coach.name を優先解決、削除時は name へフォールバック）
    val name: String = ""      // フリーテキスト（例: "田中母"）
)

@Serializable
data class TeamVehicle(
    val id: Long,
    val teamId: Long,
    val name: String, // 例: "田中車"
    val driverCandidates: List<DriverCandidate> = emptyList(),
    val normalCapacity: Int = 4, // 運転手を除く乗車可能人数（通常時）
    val canCarryLuggage: Boolean = false, // 荷物積載 OK/NG
    val luggageCapacity: Int = 2, // 荷物あり時の乗車可能人数
    val familyPlayerIds: List<Long> = emptyList(), // 同乗する自分の子ども（複数可）
    val isActive: Boolean = true, // 現在年度の同期キャッシュ
    val divisionIds: List<Long> = emptyList() // 現在年度の同期キャッシュ
)

@Serializable
data class SeasonVehicle(
    val seasonId: Long,
    val vehicleId: Long,
    val isActive: Boolean = true,
    val divisionIds: List<Long> = emptyList()
)

@Serializable
enum class ParkingType(val label: String) {
    NONE("指定なし"),
    VENUE("会場P"),
    COIN_PARKING("パーキング")
}

@Serializable
data class VehicleAssignment(
    val vehicleId: Long? = null, // 当日限りの臨時車は null
    val vehicleName: String = "",
    val driverName: String = "",
    val hasLuggage: Boolean = false,
    val parkingType: ParkingType = ParkingType.NONE,
    val parkingMemo: String = "",
    val playerIds: List<Long> = emptyList(),
    val coachIds: List<Long> = emptyList(),
    val guestRiders: List<String> = emptyList(), // 母・未所属兄弟など
    val overrideCapacity: Int? = null // 未登録の臨時車のみ使用（1..8名、null = 既定値）
)

@Serializable
data class DispatchPlan(
    val id: Long,
    val teamId: Long,
    val seasonId: Long? = null,
    val divisionId: Long? = null,
    val date: String, // "YYYY-MM-DD"
    val title: String = "",
    val destination: String = "", // AppSettings.savedLocations から選択可
    val meetingTime: String = "",
    val meetingPlace: String = "",
    val note: String = "",
    val assignments: List<VehicleAssignment> = emptyList(),
    val selfArrivalPlayerIds: List<Long> = emptyList(), // 自力（現地集合）選手
    val selfArrivalCoachIds: List<Long> = emptyList(),  // 自力（現地集合）コーチ
    val updatedAt: Long = System.currentTimeMillis()
)
