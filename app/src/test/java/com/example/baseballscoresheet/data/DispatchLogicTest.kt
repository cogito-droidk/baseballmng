package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DispatchLogicTest {

    @Test
    fun buildCopiedSeasonVehicles_handlesGraduatedSiblingsAndUnlinkedVehicles() {
        val vehiclesById = mapOf(
            // 子ども全員卒団する車
            1L to TeamVehicle(id = 1L, teamId = 1L, name = "卒団車", familyPlayerIds = listOf(101L)),
            // 兄は卒団するが弟が在籍する車
            2L to TeamVehicle(id = 2L, teamId = 1L, name = "兄弟車", familyPlayerIds = listOf(101L, 102L)),
            // 子ども未紐づけの車（監督車・OB車など）
            3L to TeamVehicle(id = 3L, teamId = 1L, name = "監督車", familyPlayerIds = emptyList())
        )
        val sourceVehicles = listOf(
            SeasonVehicle(seasonId = 10L, vehicleId = 1L, isActive = true, divisionIds = listOf(1L)),
            SeasonVehicle(seasonId = 10L, vehicleId = 2L, isActive = true, divisionIds = listOf(1L, 2L)),
            SeasonVehicle(seasonId = 10L, vehicleId = 3L, isActive = true, divisionIds = emptyList())
        )
        val newSeasonPlayers = listOf(
            SeasonPlayer(seasonId = 20L, playerId = 101L, grade = "6年", isActive = false), // 卒団
            SeasonPlayer(seasonId = 20L, playerId = 102L, grade = "4年", isActive = true)   // 在籍継続
        )

        val copied = SeasonLogic.buildCopiedSeasonVehicles(
            newSeasonId = 20L,
            sourceVehicles = sourceVehicles,
            vehiclesById = vehiclesById,
            newSeasonPlayers = newSeasonPlayers,
            deactivateGraduated = true
        ).associateBy { it.vehicleId }

        assertFalse(copied.getValue(1L).isActive)
        assertTrue(copied.getValue(2L).isActive)
        assertTrue(copied.getValue(3L).isActive)
        assertEquals(listOf(1L, 2L), copied.getValue(2L).divisionIds)
    }

    @Test
    fun autoAssignPlayers_gradeBalancedRandom_balancesGradesAndPreservesFixedAndSelfArrival() {
        val players = listOf(
            Player(1L, 1L, "6年A", "a", 1, "右投右打", "投", "6年"),
            Player(2L, 1L, "6年B", "b", 2, "右投右打", "捕", "6年"),
            Player(3L, 1L, "5年A", "c", 3, "右投右打", "一", "5年"),
            Player(4L, 1L, "5年B", "d", 4, "右投右打", "二", "5年"),
            Player(5L, 1L, "4年A", "e", 5, "右投右打", "三", "4年"), // 自力組
            Player(6L, 1L, "4年B", "f", 6, "右投右打", "遊", "4年")  // 1号車に固定配置済み
        ).associateBy { it.id }

        val vehicles = mapOf(
            10L to TeamVehicle(10L, 1L, "1号車", normalCapacity = 4, canCarryLuggage = false),
            20L to TeamVehicle(20L, 1L, "2号車", normalCapacity = 4, canCarryLuggage = false)
        )

        val initialAssignments = listOf(
            VehicleAssignment(vehicleId = 10L, vehicleName = "1号車", driverName = "運転A", playerIds = listOf(6L)),
            VehicleAssignment(vehicleId = 20L, vehicleName = "2号車", driverName = "運転B", playerIds = emptyList())
        )

        val result = DispatchLogic.autoAssignPlayers(
            assignments = initialAssignments,
            participatingPlayerIds = listOf(1L, 2L, 3L, 4L, 5L, 6L),
            selfArrivalPlayerIds = listOf(5L),
            playersById = players,
            vehiclesById = vehicles,
            mode = DispatchLogic.AutoAssignMode.GRADE_BALANCED_RANDOM,
            random = Random(42)
        )

        assertTrue(result.unassignedPlayerIds.isEmpty())
        val car1 = result.assignments[0].playerIds
        val car2 = result.assignments[1].playerIds
        // 固定メンバー6は1号車に残り、自力組5はどちらにも入らない
        assertTrue(6L in car1)
        assertFalse(5L in car1)
        assertFalse(5L in car2)
        // 6年生(1,2)が1人ずつ、5年生(3,4)が1人ずつ均等に分散される
        assertEquals(1, car1.count { players[it]?.grade == "6年" })
        assertEquals(1, car2.count { players[it]?.grade == "6年" })
        assertEquals(1, car1.count { players[it]?.grade == "5年" })
        assertEquals(1, car2.count { players[it]?.grade == "5年" })
    }

    @Test
    fun autoAssignPlayers_sameGradeGroupedAndLuggageCapacityLimit() {
        val players = listOf(
            Player(1L, 1L, "6年A", "a", 1, "右投右打", "投", "6年"),
            Player(2L, 1L, "6年B", "b", 2, "右投右打", "捕", "6年"),
            Player(3L, 1L, "5年A", "c", 3, "右投右打", "一", "5年"),
            Player(4L, 1L, "5年B", "d", 4, "右投右打", "二", "5年"),
            Player(5L, 1L, "4年A", "e", 5, "右投右打", "三", "4年")
        ).associateBy { it.id }

        // 1号車は荷物あり（上限2、うち同乗者1名いるので残り枠1）、2号車は通常3名 -> 合計枠4名（5人中1人が未割当になる）
        val vehicles = mapOf(
            10L to TeamVehicle(10L, 1L, "1号車", normalCapacity = 4, canCarryLuggage = true, luggageCapacity = 2),
            20L to TeamVehicle(20L, 1L, "2号車", normalCapacity = 3, canCarryLuggage = false)
        )
        val initialAssignments = listOf(
            VehicleAssignment(
                vehicleId = 10L,
                vehicleName = "1号車",
                driverName = "運転A",
                hasLuggage = true,
                guestRiders = listOf("母")
            ),
            VehicleAssignment(
                vehicleId = 20L,
                vehicleName = "2号車",
                driverName = "運転B",
                hasLuggage = false
            )
        )

        val result = DispatchLogic.autoAssignPlayers(
            assignments = initialAssignments,
            participatingPlayerIds = listOf(1L, 2L, 3L, 4L, 5L),
            selfArrivalPlayerIds = emptyList(),
            playersById = players,
            vehiclesById = vehicles,
            mode = DispatchLogic.AutoAssignMode.SAME_GRADE_GROUPED_RANDOM,
            random = Random(7)
        )

        // 1号車は荷物上限2 - 同乗者1 = 選手1名まで、2号車は3名まで -> 計4名配置・1名未割当
        assertEquals(1, result.assignments[0].playerIds.size)
        assertEquals(3, result.assignments[1].playerIds.size)
        assertEquals(1, result.unassignedPlayerIds.size)
    }

    @Test
    fun resolveFromAttendance_extractsPresentPlayersAndPriorityVehicles() {
        val coachesById = mapOf(
            1L to Coach(1L, 1L, "田中コーチ"),
            2L to Coach(2L, 1L, "佐藤コーチ")
        )
        val vehicles = listOf(
            TeamVehicle(10L, 1L, "田中車", driverCandidates = listOf(DriverCandidate(1L, "田中コーチ"))),
            TeamVehicle(20L, 1L, "佐藤車", driverCandidates = listOf(DriverCandidate(2L, "佐藤コーチ")))
        )
        val attendance = AttendanceRecord(
            id = 1L,
            teamId = 1L,
            date = "2026-05-10",
            playerStatuses = mapOf(
                101L to AttendanceStatus.PRESENT,
                102L to AttendanceStatus.ABSENT
            ),
            coachStatuses = mapOf(
                1L to AttendanceStatus.PRESENT,
                2L to AttendanceStatus.ABSENT
            )
        )

        val result = DispatchLogic.resolveFromAttendance(attendance, vehicles, coachesById)
        assertEquals(listOf(101L), result.participatingPlayerIds)
        assertEquals(listOf(1L), result.participatingCoachIds)
        assertEquals(setOf(10L), result.priorityVehicleIds)
    }

    @Test
    fun buildShareText_doesNotIncludeCapacityOrTeamNameAndIncludesCoaches() {
        val playersById = mapOf(
            1L to Player(1L, 1L, "山田 太郎", "やまだ", 1, "右投右打", "投", "6年"),
            2L to Player(2L, 1L, "佐藤 次郎", "さとう", 2, "右投右打", "捕", "5年")
        )
        val coachesById = mapOf(
            10L to Coach(10L, 1L, "鈴木コーチ", "コーチ"),
            11L to Coach(11L, 1L, "高橋監督", "監督")
        )
        val plan = DispatchPlan(
            id = 1L,
            teamId = 1L,
            date = "2026-05-10",
            title = "市民大会 1回戦",
            destination = "第一グラウンド",
            meetingTime = "07:30",
            meetingPlace = "小学校正門",
            assignments = listOf(
                VehicleAssignment(
                    vehicleId = 10L,
                    vehicleName = "田中車",
                    driverName = "田中母",
                    hasLuggage = true,
                    parkingType = ParkingType.VENUE,
                    playerIds = listOf(1L),
                    coachIds = listOf(10L),
                    guestRiders = listOf("弟")
                )
            ),
            selfArrivalPlayerIds = listOf(2L),
            selfArrivalCoachIds = listOf(11L)
        )

        assertEquals(3, DispatchLogic.currentRiderCount(plan.assignments.first()))
        val text = DispatchLogic.buildShareText(plan, playersById, coachesById)
        assertTrue(text.contains("田中車"))
        assertTrue(text.contains("荷物あり"))
        assertTrue(text.contains("会場P"))
        assertTrue(text.contains("山田 太郎"))
        assertTrue(text.contains("鈴木コーチ"))
        assertTrue(text.contains("高橋監督"))
        assertTrue(text.contains("自力（現地集合"))
        assertFalse(text.contains("チーム:"))
        assertFalse(text.contains("定員"))
        assertFalse(text.contains("目安"))
    }

    @Test
    fun driverResolutionCapacityAndEligibleVehicles_coverEdgeCases() {
        val cal = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.APRIL, 5) }
        assertEquals("2026-04-05", DispatchLogic.todayDateString(cal))

        val coach1 = Coach(10L, 1L, "最新コーチ名", role = "コーチ")
        val coachesById = mapOf(10L to coach1)
        val vehicle = TeamVehicle(
            id = 1L,
            teamId = 1L,
            name = "1号車",
            normalCapacity = 5,
            luggageCapacity = 3,
            canCarryLuggage = true,
            driverCandidates = listOf(
                DriverCandidate(name = "旧コーチ名", coachId = 10L),
                DriverCandidate(name = "  保護者A ", coachId = null),
                DriverCandidate(name = "最新コーチ名", coachId = null), // 重複
                DriverCandidate(name = "   ", coachId = 999L)          // 削除済みコーチかつ空名
            ),
            familyPlayerIds = listOf(100L, 101L, 100L),
            divisionIds = listOf(1L)
        )
        assertEquals(listOf("最新コーチ名", "保護者A"), DispatchLogic.resolveDriverCandidateNames(vehicle, coachesById))

        // 荷物あり/なし・臨時車 (vehicle == null)・残枠超過マイナス
        val normalAssign = VehicleAssignment(vehicleId = 1L, vehicleName = "1号車", playerIds = listOf(100L, 101L), coachIds = listOf(10L), guestRiders = listOf("母"))
        assertEquals(5, DispatchLogic.effectiveCapacity(normalAssign, vehicle))
        assertEquals(4, DispatchLogic.currentRiderCount(normalAssign))
        assertEquals(1, DispatchLogic.remainingCapacity(normalAssign, vehicle))

        val luggageAssign = normalAssign.copy(hasLuggage = true)
        assertEquals(3, DispatchLogic.effectiveCapacity(luggageAssign, vehicle))
        assertEquals(-1, DispatchLogic.remainingCapacity(luggageAssign, vehicle))

        val tempAssign = VehicleAssignment(vehicleId = null, vehicleName = "臨時車", hasLuggage = true)
        assertEquals(2, DispatchLogic.effectiveCapacity(tempAssign, null))
        assertEquals(4, DispatchLogic.effectiveCapacity(tempAssign.copy(hasLuggage = false), null))

        // createAssignmentForVehicle: 参加コーチを最優先ドライバーに選び、未配置の参加家族のみ自動配置
        val created = DispatchLogic.createAssignmentForVehicle(
            vehicle = vehicle,
            coachesById = coachesById,
            participatingPlayerIds = setOf(100L, 101L),
            alreadyPlacedOrSelfIds = setOf(101L),
            presentCoachIds = setOf(10L)
        )
        assertEquals("最新コーチ名", created.driverName)
        assertEquals(listOf(100L), created.playerIds)

        // resolveEligibleVehicles: 年度上書き・部門フィルタ（全体車両を含む）
        val teamWideVehicle = TeamVehicle(id = 2L, teamId = 1L, name = "全体車", divisionIds = emptyList(), isActive = true)
        val otherDivVehicle = TeamVehicle(id = 3L, teamId = 1L, name = "B部門車", divisionIds = listOf(2L), isActive = true)
        val eligibleDiv1 = DispatchLogic.resolveEligibleVehicles(
            vehicles = listOf(vehicle, teamWideVehicle, otherDivVehicle),
            seasonVehicles = listOf(SeasonVehicle(seasonId = 50L, vehicleId = 1L, isActive = false, divisionIds = listOf(1L))),
            teamId = 1L,
            seasonId = 50L,
            divisionId = 1L
        )
        assertEquals(listOf(2L), eligibleDiv1.map { it.id })
    }

    @Test
    fun createAssignmentForVehicle_distinguishesNullAndEmptyParticipatingPlayers() {
        val vehicle = TeamVehicle(id = 1L, teamId = 1L, name = "A号車", familyPlayerIds = listOf(10L, 11L), canCarryLuggage = false)
        val noFilter = DispatchLogic.createAssignmentForVehicle(vehicle, emptyMap(), participatingPlayerIds = null, alreadyPlacedOrSelfIds = emptySet())
        val zeroParticipants = DispatchLogic.createAssignmentForVehicle(vehicle, emptyMap(), participatingPlayerIds = emptySet(), alreadyPlacedOrSelfIds = emptySet())
        assertEquals(listOf(10L, 11L), noFilter.playerIds)
        assertEquals(emptyList<Long>(), zeroParticipants.playerIds)
    }

    @Test
    fun autoAssignPlayers_sanitizesDuplicateGhostAndLuggageOnNoLuggageVehicle() {
        val v1 = TeamVehicle(id = 1L, teamId = 1L, name = "A", normalCapacity = 4, canCarryLuggage = false)
        val v2 = TeamVehicle(id = 2L, teamId = 1L, name = "B", normalCapacity = 4, canCarryLuggage = true)
        val res = DispatchLogic.autoAssignPlayers(
            assignments = listOf(
                VehicleAssignment(vehicleId = 1L, vehicleName = "A", hasLuggage = true, playerIds = listOf(10L, 999L)),
                VehicleAssignment(vehicleId = 2L, vehicleName = "B", hasLuggage = false, playerIds = listOf(10L))
            ),
            participatingPlayerIds = listOf(10L),
            selfArrivalPlayerIds = emptyList(),
            playersById = emptyMap(),
            vehiclesById = mapOf(1L to v1, 2L to v2),
            mode = DispatchLogic.AutoAssignMode.GRADE_BALANCED_RANDOM
        )
        assertEquals(false, res.assignments[0].hasLuggage)
        assertEquals(listOf(10L), res.assignments[0].playerIds)
        assertEquals(emptyList<Long>(), res.assignments[1].playerIds)
    }

    @Test
    fun createAssignmentForVehicle_clipsAutoFamilyIdsToNormalCapacity() {
        val vehicle = TeamVehicle(
            id = 1L,
            teamId = 1L,
            name = "軽自動車",
            normalCapacity = 2,
            familyPlayerIds = listOf(10L, 11L, 12L, 13L)
        )
        val assignment = DispatchLogic.createAssignmentForVehicle(
            vehicle = vehicle,
            coachesById = emptyMap(),
            participatingPlayerIds = null,
            alreadyPlacedOrSelfIds = emptySet()
        )
        assertEquals(listOf(10L, 11L), assignment.playerIds)
    }

    @Test
    fun autoAssignPlayers_preservesManualPlayersWhenParticipatingEmpty_andDedupesCoachesAndGuests() {
        val v1 = TeamVehicle(id = 1L, teamId = 1L, name = "A", normalCapacity = 5)
        val v2 = TeamVehicle(id = 2L, teamId = 1L, name = "B", normalCapacity = 5)
        val res = DispatchLogic.autoAssignPlayers(
            assignments = listOf(
                VehicleAssignment(
                    vehicleId = 1L, vehicleName = "A",
                    playerIds = listOf(10L), coachIds = listOf(100L), guestRiders = listOf("体験A")
                ),
                VehicleAssignment(
                    vehicleId = 2L, vehicleName = "B",
                    playerIds = listOf(20L), coachIds = listOf(100L, 101L), guestRiders = listOf("体験A", "体験B")
                )
            ),
            participatingPlayerIds = emptyList(),
            selfArrivalPlayerIds = emptyList(),
            playersById = emptyMap(),
            vehiclesById = mapOf(1L to v1, 2L to v2),
            mode = DispatchLogic.AutoAssignMode.GRADE_BALANCED_RANDOM
        )
        assertEquals(listOf(10L), res.assignments[0].playerIds)
        assertEquals(listOf(20L), res.assignments[1].playerIds)
        assertEquals(listOf(100L), res.assignments[0].coachIds)
        assertEquals(listOf(101L), res.assignments[1].coachIds)
        assertEquals(listOf("体験A"), res.assignments[0].guestRiders)
        assertEquals(listOf("体験B"), res.assignments[1].guestRiders)
    }

    @Test
    fun effectiveCapacity_appliesOverrideOnlyForTempVehicleAndClampsTo1To8() {
        val tempDefault = VehicleAssignment(vehicleId = null, vehicleName = "臨時1")
        assertEquals(4, DispatchLogic.effectiveCapacity(tempDefault, null))
        assertEquals(6, DispatchLogic.effectiveCapacity(tempDefault.copy(overrideCapacity = 6), null))
        assertEquals(1, DispatchLogic.effectiveCapacity(tempDefault.copy(overrideCapacity = 0), null))
        assertEquals(8, DispatchLogic.effectiveCapacity(tempDefault.copy(overrideCapacity = 12), null))

        val registered = TeamVehicle(id = 1L, teamId = 1L, name = "田中車", normalCapacity = 5)
        assertEquals(5, DispatchLogic.effectiveCapacity(tempDefault.copy(vehicleId = 1L, overrideCapacity = 8), registered))
    }

    @Test
    fun autoAssignPlayers_allowEmptyParticipatingFilterClearsManualAssignments() {
        val v1 = TeamVehicle(id = 1L, teamId = 1L, name = "A", normalCapacity = 5)
        val res = DispatchLogic.autoAssignPlayers(
            assignments = listOf(VehicleAssignment(vehicleId = 1L, vehicleName = "A", playerIds = listOf(10L))),
            participatingPlayerIds = emptyList(),
            selfArrivalPlayerIds = emptyList(),
            playersById = emptyMap(),
            vehiclesById = mapOf(1L to v1),
            mode = DispatchLogic.AutoAssignMode.GRADE_BALANCED_RANDOM,
            allowEmptyParticipatingFilter = true
        )
        assertEquals(emptyList<Long>(), res.assignments.single().playerIds)
    }

    @Test
    fun resolveEligibleVehicles_respectsExplicitInactiveOverrideAndFallback() {
        val vOld = TeamVehicle(id = 1L, teamId = 10L, name = "A旧車", isActive = true)
        val vDeactivated = TeamVehicle(id = 2L, teamId = 10L, name = "B無効車", isActive = true)
        val sv2026 = listOf(
            SeasonVehicle(seasonId = 2026L, vehicleId = 1L, isActive = true),
            SeasonVehicle(seasonId = 2026L, vehicleId = 2L, isActive = false)
        )

        val resolved2026 = DispatchLogic.resolveEligibleVehicles(
            vehicles = listOf(vOld, vDeactivated),
            seasonVehicles = sv2026,
            teamId = 10L,
            seasonId = 2026L
        )
        assertEquals(listOf(1L), resolved2026.map { it.id })

        val resolvedAll = DispatchLogic.resolveEligibleVehicles(
            vehicles = listOf(vOld, vDeactivated),
            seasonVehicles = sv2026,
            teamId = 10L,
            seasonId = null
        )
        assertEquals(listOf(1L, 2L), resolvedAll.map { it.id })
    }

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
        val assignment = VehicleAssignment(vehicleId = 1L, vehicleName = "荷物車")
        val p1 = Player(id = 1L, teamId = 10L, name = "太郎", kana = "", defaultUniformNumber = 1, throwBat = "右投右打", defaultPosition = "投手")
        val result = DispatchLogic.autoAssignPlayers(
            assignments = listOf(assignment),
            participatingPlayerIds = listOf(1L),
            selfArrivalPlayerIds = emptyList(),
            playersById = mapOf(1L to p1),
            vehiclesById = mapOf(1L to vehicleZero),
            mode = DispatchLogic.AutoAssignMode.GRADE_BALANCED_RANDOM
        )
        assertEquals(emptyList<Long>(), result.assignments.first().playerIds)
        assertEquals(listOf(1L), result.unassignedPlayerIds)
    }
}
