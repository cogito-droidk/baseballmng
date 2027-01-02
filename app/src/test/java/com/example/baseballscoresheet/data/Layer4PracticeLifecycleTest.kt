package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Layer4PracticeLifecycleTest {

    @Test
    fun resolveFromAttendance_ignoresDeletedCoachIds() {
        val activeCoach = Coach(id = 1L, teamId = 10L, name = "現任コーチ")
        val record = AttendanceRecord(
            id = 1L,
            teamId = 10L,
            date = "2026-06-01",
            coachStatuses = mapOf(
                1L to AttendanceStatus.PRESENT,
                999L to AttendanceStatus.PRESENT
            )
        )
        val result = DispatchLogic.resolveFromAttendance(
            record = record,
            eligibleVehicles = emptyList(),
            coachesById = mapOf(1L to activeCoach)
        )
        assertEquals(listOf(1L), result.participatingCoachIds)
        assertEquals(listOf("現任コーチ"), result.presentCoachNames)
    }

    @Test
    fun autoAssignPlayers_handlesZeroCapacityVehicleWithoutCrash() {
        val vehicleZero = TeamVehicle(id = 1L, teamId = 10L, name = "荷物車", normalCapacity = 0, luggageCapacity = 0)
        val assignment = VehicleAssignment(id = 100L, vehicleId = 1L)
        val p1 = Player(id = 1L, teamId = 10L, name = "太郎", kana = "", defaultUniformNumber = 1, throwBat = "右投右打", defaultPosition = "投手")
        val result = DispatchLogic.autoAssignPlayers(
            assignments = listOf(assignment),
            vehiclesById = mapOf(1L to vehicleZero),
            participatingPlayerIds = listOf(1L),
            playersById = mapOf(1L to p1)
        )
        assertTrue(result.assignments.first().playerIds.isEmpty())
        assertEquals(listOf(1L), result.unassignedPlayerIds)
    }

    @Test
    fun practiceAnalytics_emptyPlans_returnsZeroSummaryWithoutCrash() {
        val snapshot = PracticeAnalyticsCalculator.calculate(plans = emptyList())
        assertEquals(0, snapshot.planCount)
        assertEquals(0, snapshot.totalMinutes)
        assertTrue(snapshot.categoryDistributions.isEmpty())
    }

    @Test
    fun chouseisanCsvImporter_handlesBomAndBlankLinesSafely() {
        val csv = "\uFEFF練習日程\n\n日程,6/1(土),6/2(日)\n\n山田太郎,○,×\n\n"
        val result = ChouseisanCsvImporter.parseCsv(
            bytes = csv.toByteArray(Charsets.UTF_8),
            defaultYear = 2026,
            eligiblePlayers = listOf(
                Player(id = 1L, teamId = 10L, name = "山田太郎", kana = "", defaultUniformNumber = 1, throwBat = "右投右打", defaultPosition = "投手")
            ),
            eligibleCoaches = emptyList()
        )
        assertTrue(result.events.isNotEmpty())
        assertTrue(result.members.any { it.rawName == "山田太郎" })
    }
}
