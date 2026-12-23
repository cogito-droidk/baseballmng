package com.example.baseballscoresheet.data

import kotlin.math.roundToInt

/**
 * 出欠データの集計・グラフ表示用ロジック（JVM 単体テスト可能・minSdk 24 準拠）。
 * 出席率は「参加 ÷ (参加 + 欠席)」（未定は母数から除外）で算出する。
 */
object AttendanceStatsLogic {

    /** 全体サマリー */
    data class AttendanceOverview(
        val eventCount: Int,
        val playerAverageRate: Float?,
        val coachAverageRate: Float?,
        val totalPlayerPresent: Int,
        val totalPlayerAbsent: Int,
        val totalPlayerUndecided: Int
    )

    /** 推移グラフの1データ点（イベント別 / 月別共通） */
    data class AttendanceTrendPoint(
        val key: String,
        val label: String,
        val title: String,
        val presentCount: Int,
        val absentCount: Int,
        val undecidedCount: Int,
        val rate: Float?
    )

    /** 個人別出席統計 */
    data class MemberAttendanceStat(
        val id: Long,
        val name: String,
        val subLabel: String,
        val presentCount: Int,
        val absentCount: Int,
        val undecidedCount: Int,
        val rate: Float?,
        val rosterIndex: Int
    )

    /** 個人別出席一覧の並び順 */
    enum class MemberSortOrder(val label: String) {
        RATE_DESC("出席率が高い順"),
        RATE_ASC("出席率が低い順"),
        ROSTER("名簿順")
    }

    /**
     * 出席率を算出する（参加 ÷ (参加 + 欠席)）。
     * 参加と欠席がともに 0 の場合は null を返す。
     */
    fun calcAttendanceRate(presentCount: Int, absentCount: Int): Float? {
        val denominator = presentCount + absentCount
        if (denominator <= 0) return null
        return presentCount.toFloat() / denominator
    }

    /** 出席率を表示用文字列（例: "85%" / "-"）へ整形する */
    fun formatRatePercent(rate: Float?): String {
        if (rate == null) return "-"
        return "${(rate * 100f).roundToInt()}%"
    }

    private data class ResolvedRecordContext(
        val record: AttendanceRecord,
        val eligiblePlayers: List<Player>,
        val eligibleCoaches: List<Coach>,
        val playerSummary: AttendanceLogic.AttendanceSummary,
        val coachSummary: AttendanceLogic.AttendanceSummary
    )

    private fun resolveContexts(
        records: List<AttendanceRecord>,
        players: List<Player>,
        coaches: List<Coach>,
        seasonPlayers: List<SeasonPlayer>,
        seasonCoaches: List<SeasonCoach>,
        fallbackSeasonId: Long?,
        selectedDivisionId: Long? = null
    ): List<ResolvedRecordContext> {
        val allPlayerMap = players.associateBy { it.id }
        return records.map { record ->
            val seasonId = record.seasonId ?: fallbackSeasonId
            val targetDivisionIds = if (selectedDivisionId != null) {
                listOf(selectedDivisionId)
            } else {
                record.divisionIds
            }
            val eligiblePlayers = AttendanceLogic.resolveEligiblePlayers(
                players = players,
                seasonPlayers = seasonPlayers,
                teamId = record.teamId,
                seasonId = seasonId,
                divisionIds = targetDivisionIds
            )
            val effectivePlayers = if (selectedDivisionId == null) {
                val eligibleIds = eligiblePlayers.map { it.id }.toSet()
                val fallbackPlayers = record.playerStatuses.keys
                    .filter { it !in eligibleIds }
                    .mapNotNull { id -> allPlayerMap[id]?.takeIf { !it.isTemporary } }
                eligiblePlayers + fallbackPlayers
            } else {
                eligiblePlayers
            }
            val eligibleCoaches = AttendanceLogic.resolveEligibleCoaches(
                coaches = coaches,
                seasonCoaches = seasonCoaches,
                teamId = record.teamId,
                seasonId = seasonId
            )
            ResolvedRecordContext(
                record = record,
                eligiblePlayers = effectivePlayers,
                eligibleCoaches = eligibleCoaches,
                playerSummary = AttendanceLogic.summarizePlayers(record, effectivePlayers),
                coachSummary = AttendanceLogic.summarizeCoaches(record, eligibleCoaches)
            )
        }
    }

    /** 全体のサマリー指標を集計する */
    fun buildOverview(
        records: List<AttendanceRecord>,
        players: List<Player>,
        coaches: List<Coach>,
        seasonPlayers: List<SeasonPlayer>,
        seasonCoaches: List<SeasonCoach>,
        fallbackSeasonId: Long?,
        selectedDivisionId: Long? = null
    ): AttendanceOverview {
        if (records.isEmpty()) {
            return AttendanceOverview(
                eventCount = 0,
                playerAverageRate = null,
                coachAverageRate = null,
                totalPlayerPresent = 0,
                totalPlayerAbsent = 0,
                totalPlayerUndecided = 0
            )
        }
        val contexts = resolveContexts(
            records = records,
            players = players,
            coaches = coaches,
            seasonPlayers = seasonPlayers,
            seasonCoaches = seasonCoaches,
            fallbackSeasonId = fallbackSeasonId,
            selectedDivisionId = selectedDivisionId
        )
        var playerPresent = 0
        var playerAbsent = 0
        var playerUndecided = 0
        var coachPresent = 0
        var coachAbsent = 0

        contexts.forEach { ctx ->
            playerPresent += ctx.playerSummary.presentCount
            playerAbsent += ctx.playerSummary.absentCount
            playerUndecided += ctx.playerSummary.undecidedCount
            coachPresent += ctx.coachSummary.presentCount
            coachAbsent += ctx.coachSummary.absentCount
        }

        return AttendanceOverview(
            eventCount = records.size,
            playerAverageRate = calcAttendanceRate(playerPresent, playerAbsent),
            coachAverageRate = calcAttendanceRate(coachPresent, coachAbsent),
            totalPlayerPresent = playerPresent,
            totalPlayerAbsent = playerAbsent,
            totalPlayerUndecided = playerUndecided
        )
    }

    /** イベント別推移データを日付昇順で構築する */
    fun buildEventTrend(
        records: List<AttendanceRecord>,
        players: List<Player>,
        coaches: List<Coach>,
        seasonPlayers: List<SeasonPlayer>,
        seasonCoaches: List<SeasonCoach>,
        fallbackSeasonId: Long?,
        forCoach: Boolean = false,
        selectedDivisionId: Long? = null
    ): List<AttendanceTrendPoint> {
        val sorted = records.sortedWith(
            compareBy<AttendanceRecord> { it.date }
                .thenBy { it.updatedAt }
                .thenBy { it.id }
        )
        return resolveContexts(
            records = sorted,
            players = players,
            coaches = coaches,
            seasonPlayers = seasonPlayers,
            seasonCoaches = seasonCoaches,
            fallbackSeasonId = fallbackSeasonId,
            selectedDivisionId = selectedDivisionId
        ).map { ctx ->
            val summary = if (forCoach) ctx.coachSummary else ctx.playerSummary
            AttendanceTrendPoint(
                key = ctx.record.id.toString(),
                label = formatShortDate(ctx.record.date),
                title = ctx.record.title.ifBlank { ctx.record.date },
                presentCount = summary.presentCount,
                absentCount = summary.absentCount,
                undecidedCount = summary.undecidedCount,
                rate = calcAttendanceRate(summary.presentCount, summary.absentCount)
            )
        }
    }

    /** 月別推移データを "YYYY-MM" 昇順で構築する */
    fun buildMonthlyTrend(
        records: List<AttendanceRecord>,
        players: List<Player>,
        coaches: List<Coach>,
        seasonPlayers: List<SeasonPlayer>,
        seasonCoaches: List<SeasonCoach>,
        fallbackSeasonId: Long?,
        forCoach: Boolean = false,
        selectedDivisionId: Long? = null
    ): List<AttendanceTrendPoint> {
        val contexts = resolveContexts(
            records = records,
            players = players,
            coaches = coaches,
            seasonPlayers = seasonPlayers,
            seasonCoaches = seasonCoaches,
            fallbackSeasonId = fallbackSeasonId,
            selectedDivisionId = selectedDivisionId
        )
        return contexts
            .groupBy { extractYearMonth(it.record.date) }
            .toSortedMap()
            .map { (yearMonth, list) ->
                var present = 0
                var absent = 0
                var undecided = 0
                list.forEach { ctx ->
                    val summary = if (forCoach) ctx.coachSummary else ctx.playerSummary
                    present += summary.presentCount
                    absent += summary.absentCount
                    undecided += summary.undecidedCount
                }
                AttendanceTrendPoint(
                    key = yearMonth,
                    label = formatShortYearMonth(yearMonth),
                    title = "${formatLongYearMonth(yearMonth)}（${list.size}件）",
                    presentCount = present,
                    absentCount = absent,
                    undecidedCount = undecided,
                    rate = calcAttendanceRate(present, absent)
                )
            }
    }

    /** 選手別の出席率一覧を構築する */
    fun buildPlayerStats(
        records: List<AttendanceRecord>,
        players: List<Player>,
        seasonPlayers: List<SeasonPlayer>,
        fallbackSeasonId: Long?,
        sortOrder: MemberSortOrder = MemberSortOrder.RATE_DESC,
        selectedDivisionId: Long? = null
    ): List<MemberAttendanceStat> {
        if (records.isEmpty()) return emptyList()

        val teamId = records.first().teamId
        val baseRoster = AttendanceLogic.resolveEligiblePlayers(
            players = players,
            seasonPlayers = seasonPlayers,
            teamId = teamId,
            seasonId = fallbackSeasonId,
            divisionIds = if (selectedDivisionId != null) listOf(selectedDivisionId) else emptyList()
        )
        val rosterIndexMap = baseRoster.mapIndexed { index, p -> p.id to index }.toMap()
        val allPlayerMap = players.associateBy { it.id }

        val counts = mutableMapOf<Long, MutableTriple>()
        val resolvedPlayerInfo = mutableMapOf<Long, Player>()

        records.forEach { record ->
            val seasonId = record.seasonId ?: fallbackSeasonId
            val targetDivisionIds = if (selectedDivisionId != null) {
                listOf(selectedDivisionId)
            } else {
                record.divisionIds
            }
            val eligible = AttendanceLogic.resolveEligiblePlayers(
                players = players,
                seasonPlayers = seasonPlayers,
                teamId = record.teamId,
                seasonId = seasonId,
                divisionIds = targetDivisionIds
            )
            val eligibleIds = eligible.map { it.id }.toSet()
            eligible.forEach { p ->
                resolvedPlayerInfo.putIfAbsent(p.id, p)
                val status = record.playerStatuses[p.id] ?: AttendanceStatus.UNDECIDED
                counts.getOrPut(p.id) { MutableTriple() }.add(status)
            }
            // 部門指定なし時のみ、部門外でもレコードに直接記録済みの既知選手を集計に含める
            if (selectedDivisionId == null) {
                record.playerStatuses.forEach { (playerId, status) ->
                    if (playerId !in eligibleIds) {
                        val fallbackPlayer = allPlayerMap[playerId]
                        if (fallbackPlayer != null && !fallbackPlayer.isTemporary) {
                            resolvedPlayerInfo.putIfAbsent(playerId, fallbackPlayer)
                            counts.getOrPut(playerId) { MutableTriple() }.add(status)
                        }
                    }
                }
            }
        }

        val stats = counts.mapNotNull { (playerId, triple) ->
            val player = resolvedPlayerInfo[playerId] ?: return@mapNotNull null
            val subParts = buildList {
                if (player.hasUniformNumber) add("#${player.defaultUniformNumber}")
                if (player.grade.isNotBlank()) add(player.grade)
            }
            MemberAttendanceStat(
                id = player.id,
                name = player.name,
                subLabel = subParts.joinToString(" "),
                presentCount = triple.present,
                absentCount = triple.absent,
                undecidedCount = triple.undecided,
                rate = calcAttendanceRate(triple.present, triple.absent),
                rosterIndex = rosterIndexMap[player.id] ?: Int.MAX_VALUE
            )
        }

        return sortMemberStats(stats, sortOrder)
    }

    /** コーチ別の出席率一覧を構築する */
    fun buildCoachStats(
        records: List<AttendanceRecord>,
        coaches: List<Coach>,
        seasonCoaches: List<SeasonCoach>,
        fallbackSeasonId: Long?,
        sortOrder: MemberSortOrder = MemberSortOrder.RATE_DESC
    ): List<MemberAttendanceStat> {
        if (records.isEmpty()) return emptyList()

        val teamId = records.first().teamId
        val baseRoster = AttendanceLogic.resolveEligibleCoaches(
            coaches = coaches,
            seasonCoaches = seasonCoaches,
            teamId = teamId,
            seasonId = fallbackSeasonId
        )
        val rosterIndexMap = baseRoster.mapIndexed { index, c -> c.id to index }.toMap()
        val allCoachMap = coaches.associateBy { it.id }

        val counts = mutableMapOf<Long, MutableTriple>()
        val resolvedCoachInfo = mutableMapOf<Long, Coach>()

        records.forEach { record ->
            val seasonId = record.seasonId ?: fallbackSeasonId
            val eligible = AttendanceLogic.resolveEligibleCoaches(
                coaches = coaches,
                seasonCoaches = seasonCoaches,
                teamId = record.teamId,
                seasonId = seasonId
            )
            val eligibleIds = eligible.map { it.id }.toSet()
            eligible.forEach { c ->
                resolvedCoachInfo.putIfAbsent(c.id, c)
                val status = record.coachStatuses[c.id] ?: AttendanceStatus.UNDECIDED
                counts.getOrPut(c.id) { MutableTriple() }.add(status)
            }
            record.coachStatuses.forEach { (coachId, status) ->
                if (coachId !in eligibleIds) {
                    val fallbackCoach = allCoachMap[coachId]
                    if (fallbackCoach != null) {
                        resolvedCoachInfo.putIfAbsent(coachId, fallbackCoach)
                        counts.getOrPut(coachId) { MutableTriple() }.add(status)
                    }
                }
            }
        }

        val stats = counts.mapNotNull { (coachId, triple) ->
            val coach = resolvedCoachInfo[coachId] ?: return@mapNotNull null
            val subParts = buildList {
                if (coach.role.isNotBlank()) add(coach.role)
                if (coach.label.isNotBlank()) add(coach.label)
            }
            MemberAttendanceStat(
                id = coach.id,
                name = coach.name,
                subLabel = subParts.joinToString(" "),
                presentCount = triple.present,
                absentCount = triple.absent,
                undecidedCount = triple.undecided,
                rate = calcAttendanceRate(triple.present, triple.absent),
                rosterIndex = rosterIndexMap[coach.id] ?: Int.MAX_VALUE
            )
        }

        return sortMemberStats(stats, sortOrder)
    }

    private fun sortMemberStats(
        stats: List<MemberAttendanceStat>,
        sortOrder: MemberSortOrder
    ): List<MemberAttendanceStat> {
        return when (sortOrder) {
            MemberSortOrder.RATE_DESC -> stats.sortedWith(
                compareByDescending<MemberAttendanceStat> { it.rate ?: -1f }
                    .thenByDescending { it.presentCount }
                    .thenBy { it.rosterIndex }
                    .thenBy { it.name }
            )
            MemberSortOrder.RATE_ASC -> stats.sortedWith(
                compareBy<MemberAttendanceStat> { it.rate ?: Float.MAX_VALUE }
                    .thenByDescending { it.absentCount }
                    .thenBy { it.rosterIndex }
                    .thenBy { it.name }
            )
            MemberSortOrder.ROSTER -> stats.sortedWith(
                compareBy<MemberAttendanceStat> { it.rosterIndex }
                    .thenBy { it.name }
                    .thenBy { it.id }
            )
        }
    }

    private class MutableTriple {
        var present: Int = 0
        var absent: Int = 0
        var undecided: Int = 0

        fun add(status: AttendanceStatus) {
            when (status) {
                AttendanceStatus.PRESENT -> present++
                AttendanceStatus.ABSENT -> absent++
                AttendanceStatus.UNDECIDED -> undecided++
            }
        }
    }

    private fun formatShortDate(date: String): String {
        val parts = date.split("-")
        return if (parts.size == 3) {
            val m = parts[1].trimStart('0').ifEmpty { "0" }
            val d = parts[2].trimStart('0').ifEmpty { "0" }
            "$m/$d"
        } else {
            date.take(5)
        }
    }

    private fun extractYearMonth(date: String): String {
        return if (date.length >= 7 && date[4] == '-') {
            date.substring(0, 7)
        } else {
            "0000-00"
        }
    }

    private fun formatShortYearMonth(ym: String): String {
        val parts = ym.split("-")
        return if (parts.size == 2 && parts[0] != "0000") {
            "${parts[1].trimStart('0').ifEmpty { "0" }}月"
        } else {
            "不明"
        }
    }

    private fun formatLongYearMonth(ym: String): String {
        val parts = ym.split("-")
        return if (parts.size == 2 && parts[0] != "0000") {
            "${parts[0]}年${parts[1].trimStart('0').ifEmpty { "0" }}月"
        } else {
            "日付不明"
        }
    }
}
