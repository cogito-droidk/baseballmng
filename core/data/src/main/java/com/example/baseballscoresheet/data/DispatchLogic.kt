package com.example.baseballscoresheet.data

import java.util.Calendar
import java.util.Locale
import kotlin.random.Random

/**
 * 配車設定・自動振り分け・出欠連動・共有テキスト生成のための純粋ロジック群。
 * minSdk=24 準拠のため java.time は使用せず Calendar を用いる。
 */
object DispatchLogic {

    enum class AutoAssignMode(val label: String) {
        GRADE_BALANCED_RANDOM("学年均等ランダム"),
        SAME_GRADE_GROUPED_RANDOM("同学年かためるランダム")
    }

    data class AutoAssignResult(
        val assignments: List<VehicleAssignment>,
        val unassignedPlayerIds: List<Long>,
        val sanitizedSelfArrivalPlayerIds: List<Long> = emptyList()
    )

    data class AttendanceDispatchImportResult(
        val participatingPlayerIds: List<Long>,
        val participatingCoachIds: List<Long>,
        val priorityVehicleIds: Set<Long>,
        val presentCoachNames: List<String>
    )

    /** 今日の日付を "YYYY-MM-DD" 形式で返す */
    fun todayDateString(calendar: Calendar = Calendar.getInstance()): String {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    /**
     * ドライバー候補の表示名を解決する。
     * coachId が登録コーチに存在する場合は最新の Coach.name を優先し、削除済みなら candidate.name へフォールバック。
     */
    fun resolveDriverCandidateName(
        candidate: DriverCandidate,
        coachesById: Map<Long, Coach>
    ): String {
        val fromCoach = candidate.coachId?.let { coachesById[it]?.name?.trim() }
        return if (!fromCoach.isNullOrEmpty()) fromCoach else candidate.name.trim()
    }

    /** 車両のドライバー候補名一覧（重複・空文字除外） */
    fun resolveDriverCandidateNames(
        vehicle: TeamVehicle,
        coachesById: Map<Long, Coach>
    ): List<String> {
        return vehicle.driverCandidates
            .map { resolveDriverCandidateName(it, coachesById) }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    /**
     * 対象年度・部門の有効車両一覧を解決する。
     * divisionId == null の場合はチーム全体の有効車両、指定時は該当部門または部門未設定（全体）車両を返す。
     */
    fun resolveEligibleVehicles(
        vehicles: List<TeamVehicle>,
        seasonVehicles: List<SeasonVehicle>,
        teamId: Long,
        seasonId: Long?,
        divisionId: Long? = null
    ): List<TeamVehicle> {
        val svMap = if (seasonId != null) {
            seasonVehicles.filter { it.seasonId == seasonId }.associateBy { it.vehicleId }
        } else {
            emptyMap()
        }
        return vehicles
            .asSequence()
            .filter { it.teamId == teamId }
            .mapNotNull { v ->
                if (seasonId != null) {
                    val sv = svMap[v.id] ?: return@mapNotNull null
                    v.withSeason(sv)
                } else {
                    v
                }
            }
            .filter { it.isActive }
            .filter { v ->
                divisionId == null || v.divisionIds.isEmpty() || divisionId in v.divisionIds
            }
            .sortedWith(compareBy<TeamVehicle> { it.name }.thenBy { it.id })
            .toList()
    }

    const val MIN_TEMP_CAPACITY = 1
    const val MAX_TEMP_CAPACITY = 8

    /** 1台の乗車可能人数目安（荷物あり時は luggageCapacity、通常時は normalCapacity。臨時車は overrideCapacity 優先・既定 4 / 2） */
    fun effectiveCapacity(
        assignment: VehicleAssignment,
        vehicle: TeamVehicle?
    ): Int {
        return if (vehicle != null) {
            if (assignment.hasLuggage && vehicle.canCarryLuggage) {
                vehicle.luggageCapacity.coerceAtLeast(0)
            } else {
                vehicle.normalCapacity.coerceAtLeast(0)
            }
        } else {
            val override = assignment.overrideCapacity
            if (override != null) {
                override.coerceIn(MIN_TEMP_CAPACITY, MAX_TEMP_CAPACITY)
            } else {
                if (assignment.hasLuggage) 2 else 4
            }
        }
    }

    /** 1台の現在乗車人数（選手 + コーチ + 同乗者） */
    fun currentRiderCount(assignment: VehicleAssignment): Int =
        assignment.playerIds.size + assignment.coachIds.size + assignment.guestRiders.size

    /** 1台の残り枠目安（マイナスになり得る：超過表示用） */
    fun remainingCapacity(
        assignment: VehicleAssignment,
        vehicle: TeamVehicle?
    ): Int = effectiveCapacity(assignment, vehicle) - currentRiderCount(assignment)

    /**
     * 登録車両を配車に追加する際の初期割り当てを生成する。
     * - 紐づく自分の子ども（familyPlayerIds）のうち、当日参加かつ他車/自力に未配置の選手を自動配置する。
     * - ドライバーは先頭候補（出欠で参加しているコーチ候補があれば最優先）を初期設定する。
     */
    fun createAssignmentForVehicle(
        vehicle: TeamVehicle,
        coachesById: Map<Long, Coach>,
        participatingPlayerIds: Set<Long>?,
        alreadyPlacedOrSelfIds: Set<Long>,
        presentCoachIds: Set<Long> = emptySet()
    ): VehicleAssignment {
        val preferredDriver = vehicle.driverCandidates
            .firstOrNull { it.coachId != null && it.coachId in presentCoachIds }
            ?.let { resolveDriverCandidateName(it, coachesById) }
            ?.takeIf { it.isNotEmpty() }
            ?: resolveDriverCandidateNames(vehicle, coachesById).firstOrNull().orEmpty()

        val autoFamilyIds = vehicle.familyPlayerIds
            .distinct()
            .filter { id ->
                (participatingPlayerIds == null || id in participatingPlayerIds) &&
                    id !in alreadyPlacedOrSelfIds
            }
            .take(vehicle.normalCapacity.coerceAtLeast(0))

        return VehicleAssignment(
            vehicleId = vehicle.id,
            vehicleName = vehicle.name,
            driverName = preferredDriver,
            hasLuggage = false,
            parkingType = ParkingType.NONE,
            parkingMemo = "",
            playerIds = autoFamilyIds,
            guestRiders = emptyList()
        )
    }

    /**
     * 未割当の参加選手を自動振り分けする。
     * - すでに各車に配置済みの選手（自分の子ども等）および selfArrivalPlayerIds（自力組）は固定として維持する。
     * - 各車の残り枠目安（effectiveCapacity - (playerIds + guestRiders)）を超えて割り当てない。
     * - 枠が足りない場合はエラーにせず、未割当のまま unassignedPlayerIds として返す。
     */
    fun autoAssignPlayers(
        assignments: List<VehicleAssignment>,
        participatingPlayerIds: List<Long>,
        selfArrivalPlayerIds: List<Long>,
        playersById: Map<Long, Player>,
        vehiclesById: Map<Long, TeamVehicle>,
        mode: AutoAssignMode,
        random: Random = Random.Default,
        allowEmptyParticipatingFilter: Boolean = false
    ): AutoAssignResult {
        val participatingSet = participatingPlayerIds.toSet()
        val hasParticipatingFilter = allowEmptyParticipatingFilter || participatingSet.isNotEmpty()
        val seenAcrossCars = mutableSetOf<Long>()
        val seenCoachesAcrossCars = mutableSetOf<Long>()
        val seenGuestsAcrossCars = mutableSetOf<String>()
        val sanitizedInputAssignments = assignments.map { a ->
            val v = a.vehicleId?.let { vehiclesById[it] }
            val safeLuggage = if (v != null && !v.canCarryLuggage) false else a.hasLuggage
            val cleanedIds = a.playerIds.distinct().filter { id ->
                (!hasParticipatingFilter || id in participatingSet) && seenAcrossCars.add(id)
            }
            val cleanedCoachIds = a.coachIds.distinct().filter { id ->
                seenCoachesAcrossCars.add(id)
            }
            val cleanedGuests = a.guestRiders
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .filter { name -> seenGuestsAcrossCars.add(name) }
            a.copy(
                playerIds = cleanedIds,
                coachIds = cleanedCoachIds,
                guestRiders = cleanedGuests,
                hasLuggage = safeLuggage
            )
        }
        val fixedAssignedIds = seenAcrossCars.toSet()
        // 配車済み選手は selfArrivalPlayerIds（自力組）から自動除外し重複を防ぐ
        val sanitizedSelfArrival = selfArrivalPlayerIds.distinct().filter { it !in fixedAssignedIds }
        val selfSet = sanitizedSelfArrival.toSet()
        val unassignedIds = participatingPlayerIds
            .distinct()
            .filter { it !in fixedAssignedIds && it !in selfSet }

        if (sanitizedInputAssignments.isEmpty() || unassignedIds.isEmpty()) {
            return AutoAssignResult(
                assignments = sanitizedInputAssignments,
                unassignedPlayerIds = unassignedIds,
                sanitizedSelfArrivalPlayerIds = sanitizedSelfArrival
            )
        }

        val mutablePlayersPerCar = sanitizedInputAssignments.map { it.playerIds.toMutableList() }
        val remainingPerCar = sanitizedInputAssignments.mapIndexed { idx, a ->
            val v = a.vehicleId?.let { vehiclesById[it] }
            remainingCapacity(a, v).coerceAtLeast(0)
        }.toIntArray()

        fun gradeOf(playerId: Long): String =
            playersById[playerId]?.grade?.trim().orEmpty().ifEmpty { "未設定" }

        fun gradeRankOf(grade: String): Int = when (grade) {
            "6年" -> 0
            "5年" -> 1
            "4年" -> 2
            "3年" -> 3
            "2年" -> 4
            "1年" -> 5
            Player.GRADE_PRE_ENROLLED -> 6
            "一般" -> 7
            else -> 8
        }

        val remainingUnassigned = mutableListOf<Long>()

        when (mode) {
            AutoAssignMode.GRADE_BALANCED_RANDOM -> {
                // 学年ごとにシャッフルし、各車の同学年人数が偏らないようラウンドロビン的に配置
                val groupedByGrade = unassignedIds
                    .groupBy { gradeOf(it) }
                    .entries
                    .sortedBy { gradeRankOf(it.key) }
                    .map { it.key to it.value.shuffled(random) }

                for ((grade, memberIds) in groupedByGrade) {
                    for (playerId in memberIds) {
                        val candidateIndices = remainingPerCar.indices.filter { remainingPerCar[it] > 0 }
                        if (candidateIndices.isEmpty()) {
                            remainingUnassigned.add(playerId)
                            continue
                        }
                        // その学年の既存人数が最も少ない車 → 残り枠が多い車 → ランダム の優先順
                        val minSameGrade = candidateIndices.minOf { carIdx ->
                            mutablePlayersPerCar[carIdx].count { gradeOf(it) == grade }
                        }
                        val bestGradeCars = candidateIndices.filter { carIdx ->
                            mutablePlayersPerCar[carIdx].count { gradeOf(it) == grade } == minSameGrade
                        }
                        val maxRemaining = bestGradeCars.maxOf { remainingPerCar[it] }
                        val bestCars = bestGradeCars.filter { remainingPerCar[it] == maxRemaining }
                        val chosenCar = bestCars[random.nextInt(bestCars.size)]

                        mutablePlayersPerCar[chosenCar].add(playerId)
                        remainingPerCar[chosenCar]--
                    }
                }
            }

            AutoAssignMode.SAME_GRADE_GROUPED_RANDOM -> {
                // 学年ブロック順もブロック内もランダム化し、同学年がなるべく同じ車に固まるよう詰める
                val shuffledBlocks = unassignedIds
                    .groupBy { gradeOf(it) }
                    .entries
                    .shuffled(random)
                    .map { it.key to it.value.shuffled(random) }

                for ((grade, memberIds) in shuffledBlocks) {
                    var queue = memberIds
                    while (queue.isNotEmpty()) {
                        val candidateIndices = remainingPerCar.indices.filter { remainingPerCar[it] > 0 }
                        if (candidateIndices.isEmpty()) {
                            remainingUnassigned.addAll(queue)
                            break
                        }
                        // 既に同学年がいる車があれば最優先、次にブロック全員が入る最小の空き車、なければ最大空き車
                        val sameGradeCars = candidateIndices.filter { carIdx ->
                            mutablePlayersPerCar[carIdx].any { gradeOf(it) == grade }
                        }
                        val chosenCar = when {
                            sameGradeCars.isNotEmpty() -> {
                                val maxRem = sameGradeCars.maxOf { remainingPerCar[it] }
                                val pool = sameGradeCars.filter { remainingPerCar[it] == maxRem }
                                pool[random.nextInt(pool.size)]
                            }
                            candidateIndices.any { remainingPerCar[it] >= queue.size } -> {
                                val fitting = candidateIndices.filter { remainingPerCar[it] >= queue.size }
                                val minFit = fitting.minOf { remainingPerCar[it] }
                                val pool = fitting.filter { remainingPerCar[it] == minFit }
                                pool[random.nextInt(pool.size)]
                            }
                            else -> {
                                val maxRem = candidateIndices.maxOf { remainingPerCar[it] }
                                val pool = candidateIndices.filter { remainingPerCar[it] == maxRem }
                                pool[random.nextInt(pool.size)]
                            }
                        }
                        val takeCount = minOf(queue.size, remainingPerCar[chosenCar])
                        val toAdd = queue.take(takeCount)
                        mutablePlayersPerCar[chosenCar].addAll(toAdd)
                        remainingPerCar[chosenCar] -= takeCount
                        queue = queue.drop(takeCount)
                    }
                }
            }
        }

        val updatedAssignments = sanitizedInputAssignments.mapIndexed { idx, a ->
            a.copy(playerIds = mutablePlayersPerCar[idx].distinct())
        }
        return AutoAssignResult(
            assignments = updatedAssignments,
            unassignedPlayerIds = remainingUnassigned,
            sanitizedSelfArrivalPlayerIds = sanitizedSelfArrival
        )
    }

    /**
     * 出欠レコード（AttendanceRecord）から配車作成画面へのゆるい取り込み結果を解決する。
     * - PRESENT 選手を参加選手ID一覧に
     * - PRESENT コーチが DriverCandidate.coachId に紐づく車両を「当日配車候補」として抽出
     */
    fun resolveFromAttendance(
        record: AttendanceRecord,
        eligibleVehicles: List<TeamVehicle>,
        coachesById: Map<Long, Coach>
    ): AttendanceDispatchImportResult {
        val presentPlayerIds = record.playerStatuses
            .filterValues { it == AttendanceStatus.PRESENT }
            .keys
            .sorted()

        val presentCoachIds = record.coachStatuses
            .filterValues { it == AttendanceStatus.PRESENT }
            .keys
            .filter { it in coachesById }
            .toSet()

        val priorityVehicleIds = eligibleVehicles
            .filter { vehicle ->
                vehicle.driverCandidates.any { it.coachId != null && it.coachId in presentCoachIds }
            }
            .map { it.id }
            .toSet()

        val presentCoachNames = presentCoachIds
            .mapNotNull { coachesById[it]?.name?.trim()?.takeIf { n -> n.isNotEmpty() } }
            .distinct()

        return AttendanceDispatchImportResult(
            participatingPlayerIds = presentPlayerIds,
            participatingCoachIds = presentCoachIds.sorted(),
            priorityVehicleIds = priorityVehicleIds,
            presentCoachNames = presentCoachNames
        )
    }

    /**
     * 共有用テキストを生成する（LINE 等での保護者・コーチ共有向け）。
     * ※ 要件によりチーム名・定員数は表示しない。
     */
    fun buildShareText(
        plan: DispatchPlan,
        playersById: Map<Long, Player>,
        coachesById: Map<Long, Coach> = emptyMap()
    ): String {
        val sb = StringBuilder()
        sb.appendLine("【配車のお知らせ】${plan.title.ifBlank { "配車表" }}")
        sb.appendLine("日程: ${plan.date}")
        if (plan.destination.isNotBlank()) sb.appendLine("行き先: ${plan.destination}")
        if (plan.meetingTime.isNotBlank() || plan.meetingPlace.isNotBlank()) {
            val meeting = listOf(plan.meetingTime, plan.meetingPlace)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString(" / ")
            sb.appendLine("集合: $meeting")
        }
        if (plan.note.isNotBlank()) {
            sb.appendLine("連絡: ${plan.note.trim()}")
        }
        sb.appendLine()

        plan.assignments.forEachIndexed { idx, a ->
            val tags = buildList {
                if (a.hasLuggage) add("荷物あり")
                if (a.parkingType != ParkingType.NONE) add(a.parkingType.label)
            }
            val tagStr = if (tags.isNotEmpty()) " [${tags.joinToString("・")}]" else ""
            sb.appendLine("■ ${idx + 1}. ${a.vehicleName.ifBlank { "配車${idx + 1}" }}$tagStr")
            if (a.driverName.isNotBlank()) {
                sb.appendLine("  運転: ${a.driverName}")
            }
            if (a.parkingMemo.isNotBlank()) {
                sb.appendLine("  駐車メモ: ${a.parkingMemo.trim()}")
            }
            val riderLines = buildList {
                a.playerIds.forEach { pid ->
                    val p = playersById[pid]
                    if (p != null) {
                        val gradeTag = p.grade.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()
                        add("${p.name}$gradeTag")
                    }
                }
                a.coachIds.forEach { cid ->
                    val c = coachesById[cid]
                    if (c != null) {
                        val roleTag = c.role.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()
                        add("${c.name}$roleTag")
                    }
                }
                a.guestRiders.forEach { guest ->
                    val trimmed = guest.trim()
                    if (trimmed.isNotEmpty()) add(trimmed)
                }
            }
            if (riderLines.isEmpty()) {
                sb.appendLine("  同乗: なし")
            } else {
                sb.appendLine("  同乗(${riderLines.size}名): ${riderLines.joinToString("、")}")
            }
            sb.appendLine()
        }

        val selfNames = buildList {
            plan.selfArrivalPlayerIds.forEach { pid ->
                val p = playersById[pid]
                if (p != null) {
                    val gradeTag = p.grade.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()
                    add("${p.name}$gradeTag")
                }
            }
            plan.selfArrivalCoachIds.forEach { cid ->
                val c = coachesById[cid]
                if (c != null) {
                    val roleTag = c.role.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()
                    add("${c.name}$roleTag")
                }
            }
        }
        if (selfNames.isNotEmpty()) {
            sb.appendLine("■ 自力（現地集合・${selfNames.size}名）")
            sb.appendLine("  ${selfNames.joinToString("、")}")
        }

        return sb.toString().trimEnd()
    }
}
