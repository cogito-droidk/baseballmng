package com.example.baseballscoresheet.data

import java.util.Calendar
import java.util.Locale

/**
 * 出欠管理・他機能（練習メニュー / スタメン検討）とのゆるい連携のための純粋ロジック群。
 * minSdk=24 準拠のため java.time は使用せず Calendar を用いる。
 */
object AttendanceLogic {

    /** 出席状況のサマリー人数 */
    data class AttendanceSummary(
        val presentCount: Int,
        val absentCount: Int,
        val undecidedCount: Int
    ) {
        val totalCount: Int get() = presentCount + absentCount + undecidedCount
    }

    /** 出欠レコードから練習メニュー編集画面へ取り込む変換結果 */
    data class PracticeAttendanceImportResult(
        val participatingPlayerIds: List<Long>,
        val playerAttendances: Map<Long, String>,
        val participatingCoachNames: List<String>,
        val coachAttendances: Map<String, String>,
        val guestPlayerNames: List<String>
    )

    /** スタメン検討画面での出欠参照・欠席フィルタ結果 */
    data class LineupAttendanceFilterResult(
        val visiblePlayers: List<Player>,
        val absentPlayerIds: Set<Long>,
        val playerNotes: Map<Long, String>
    )

    /** 今日の日付を "YYYY-MM-DD" 形式で返す */
    fun todayDateString(calendar: Calendar = Calendar.getInstance()): String {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    /** 1タップトグルの次の状態を返す（未定 -> 参加 -> 欠席 -> 未定） */
    fun nextStatus(current: AttendanceStatus): AttendanceStatus {
        return when (current) {
            AttendanceStatus.UNDECIDED -> AttendanceStatus.PRESENT
            AttendanceStatus.PRESENT -> AttendanceStatus.ABSENT
            AttendanceStatus.ABSENT -> AttendanceStatus.UNDECIDED
        }
    }

    /**
     * 対象年度・選択部門のアクティブ選手一覧を解決する（卒団済み・仮選手を除外）。
     * divisionIds が空の場合はチーム全体のアクティブ選手を返す。
     */
    fun resolveEligiblePlayers(
        players: List<Player>,
        seasonPlayers: List<SeasonPlayer>,
        teamId: Long,
        seasonId: Long?,
        divisionIds: List<Long> = emptyList()
    ): List<Player> {
        val spMap = if (seasonId != null) {
            seasonPlayers.filter { it.seasonId == seasonId }.associateBy { it.playerId }
        } else {
            emptyMap()
        }
        val targetDivisions = divisionIds.toSet()
        return players
            .asSequence()
            .filter { it.teamId == teamId && !it.isTemporary }
            .map { player ->
                SeasonLogic.resolvePlayerForSeason(player, seasonId, spMap[player.id])
            }
            .filter { it.isActive }
            .filter { player ->
                targetDivisions.isEmpty() || player.divisionIds.any { it in targetDivisions }
            }
            .toList()
            .sortedForRoster()
    }

    /**
     * 対象年度のアクティブコーチ一覧を解決する（非アクティブ・卒団済みを除外）。
     */
    fun resolveEligibleCoaches(
        coaches: List<Coach>,
        seasonCoaches: List<SeasonCoach>,
        teamId: Long,
        seasonId: Long?
    ): List<Coach> {
        val scMap = if (seasonId != null) {
            seasonCoaches.filter { it.seasonId == seasonId }.associateBy { it.coachId }
        } else {
            emptyMap()
        }
        return coaches
            .asSequence()
            .filter { it.teamId == teamId }
            .map { coach ->
                SeasonLogic.resolveCoachForSeason(coach, seasonId, scMap[coach.id])
            }
            .filter { it.isActive }
            .toList()
            .sortedByRoleAndLabel()
    }

    /**
     * 集計対象選手リストを共通ルールで解決する。
     * - [includeFallbackResponded] が true の場合は、対象外でも既に回答済みの非仮登録選手を末尾へ含める。
     */
    fun resolveEffectivePlayers(
        record: AttendanceRecord,
        eligiblePlayers: List<Player>,
        allPlayerMap: Map<Long, Player>,
        includeFallbackResponded: Boolean
    ): List<Player> {
        if (!includeFallbackResponded) return eligiblePlayers
        val eligibleIds = eligiblePlayers.map { it.id }.toSet()
        val fallbackPlayers = record.playerStatuses.keys
            .filter { it !in eligibleIds }
            .mapNotNull { id -> allPlayerMap[id]?.takeIf { !it.isTemporary } }
        return eligiblePlayers + fallbackPlayers
    }

    /**
     * 選手の出欠サマリーを集計する。
     * eligiblePlayers が指定された場合は対象選手ベースで未登録を未定として集計し、
     * 空の場合はレコード内に保存されている playerStatuses のみを集計する。
     */
    fun summarizePlayers(
        record: AttendanceRecord,
        eligiblePlayers: List<Player> = emptyList(),
        allPlayerMap: Map<Long, Player> = emptyMap(),
        includeFallbackResponded: Boolean = false
    ): AttendanceSummary {
        val targetPlayers = if (eligiblePlayers.isNotEmpty() && includeFallbackResponded) {
            resolveEffectivePlayers(record, eligiblePlayers, allPlayerMap, includeFallbackResponded = true)
        } else {
            eligiblePlayers
        }
        var present = 0
        var absent = 0
        var undecided = 0
        if (targetPlayers.isNotEmpty()) {
            targetPlayers.forEach { player ->
                when (record.playerStatuses[player.id] ?: AttendanceStatus.UNDECIDED) {
                    AttendanceStatus.PRESENT -> present++
                    AttendanceStatus.ABSENT -> absent++
                    AttendanceStatus.UNDECIDED -> undecided++
                }
            }
        } else {
            record.playerStatuses.values.forEach { status ->
                when (status) {
                    AttendanceStatus.PRESENT -> present++
                    AttendanceStatus.ABSENT -> absent++
                    AttendanceStatus.UNDECIDED -> undecided++
                }
            }
        }
        return AttendanceSummary(present, absent, undecided)
    }

    /** コーチの出欠サマリーを集計する */
    fun summarizeCoaches(
        record: AttendanceRecord,
        eligibleCoaches: List<Coach> = emptyList()
    ): AttendanceSummary {
        var present = 0
        var absent = 0
        var undecided = 0
        if (eligibleCoaches.isNotEmpty()) {
            eligibleCoaches.forEach { coach ->
                when (record.coachStatuses[coach.id] ?: AttendanceStatus.UNDECIDED) {
                    AttendanceStatus.PRESENT -> present++
                    AttendanceStatus.ABSENT -> absent++
                    AttendanceStatus.UNDECIDED -> undecided++
                }
            }
        } else {
            record.coachStatuses.values.forEach { status ->
                when (status) {
                    AttendanceStatus.PRESENT -> present++
                    AttendanceStatus.ABSENT -> absent++
                    AttendanceStatus.UNDECIDED -> undecided++
                }
            }
        }
        return AttendanceSummary(present, absent, undecided)
    }

    /**
     * 取り込みピッカー用に、対象日（同日）のレコードを最優先し、残りを日付降順・更新日時降順で並べる。
     */
    fun sortRecordsForPicker(
        records: List<AttendanceRecord>,
        targetDate: String?
    ): List<AttendanceRecord> {
        val normalizedDate = targetDate?.trim().orEmpty()
        return records.sortedWith(
            compareByDescending<AttendanceRecord> { normalizedDate.isNotEmpty() && it.date == normalizedDate }
                .thenByDescending { it.date }
                .thenByDescending { it.updatedAt }
                .thenByDescending { it.id }
        )
    }

    /**
     * 出欠レコードを練習メニュー編集画面の参加リスト形式へ変換する。
     * - PRESENT の選手IDを participatingPlayerIds へ
     * - PRESENT の選手の playerNotes（非空）を playerAttendances へ
     * - PRESENT のコーチIDをコーチ名に解決して participatingCoachNames へ
     * - PRESENT のコーチの coachNotes（非空）を coachAttendances へ
     * - guestPlayerNames（trim/非空/重複除去）をそのまま反映
     */
    fun toPracticeImportResult(
        record: AttendanceRecord,
        teamCoaches: List<Coach>,
        teamPlayers: List<Player> = emptyList(),
        eligiblePlayerIds: Set<Long>? = null,
        eligibleCoachIds: Set<Long>? = null
    ): PracticeAttendanceImportResult {
        val rawPresentPlayerIds = record.playerStatuses
            .filterValues { it == AttendanceStatus.PRESENT }
            .keys
        val presentPlayerIdSet = if (eligiblePlayerIds != null) {
            rawPresentPlayerIds.intersect(eligiblePlayerIds)
        } else {
            rawPresentPlayerIds
        }

        val orderedPlayerIds = if (teamPlayers.isNotEmpty()) {
            val fromRoster = teamPlayers
                .filter { it.id in presentPlayerIdSet }
                .map { it.id }
            val extras = if (eligiblePlayerIds != null) {
                emptyList()
            } else {
                presentPlayerIdSet.filterNot { id -> fromRoster.contains(id) }.sorted()
            }
            fromRoster + extras
        } else {
            presentPlayerIdSet.sorted()
        }

        val playerAttendances = buildMap<Long, String> {
            orderedPlayerIds.forEach { playerId ->
                val note = record.playerNotes[playerId]?.trim().orEmpty()
                if (note.isNotEmpty()) {
                    put(playerId, note)
                }
            }
        }

        val rawPresentCoachIds = record.coachStatuses
            .filterValues { it == AttendanceStatus.PRESENT }
            .keys
        val presentCoachIdSet = if (eligibleCoachIds != null) {
            rawPresentCoachIds.intersect(eligibleCoachIds)
        } else {
            rawPresentCoachIds
        }

        val matchedCoaches = teamCoaches
            .filter { it.id in presentCoachIdSet && it.name.isNotBlank() }

        val nameCounts = matchedCoaches.groupingBy { it.name.trim() }.eachCount()
        val usedDisplayNames = mutableSetOf<String>()
        val resolvedCoachDisplayPairs = matchedCoaches.map { coach ->
            val baseName = coach.name.trim()
            val candidate = if ((nameCounts[baseName] ?: 0) <= 1) {
                baseName
            } else {
                val hint = coach.label.trim().ifEmpty { coach.role.trim() }
                if (hint.isNotEmpty()) "$baseName ($hint)" else baseName
            }
            val displayName = if (candidate !in usedDisplayNames) {
                candidate
            } else {
                var suffix = 2
                while ("$candidate #$suffix" in usedDisplayNames) {
                    suffix++
                }
                "$candidate #$suffix"
            }
            usedDisplayNames.add(displayName)
            coach to displayName
        }

        val participatingCoachNames = resolvedCoachDisplayPairs.map { it.second }

        val coachAttendances = buildMap<String, String> {
            resolvedCoachDisplayPairs.forEach { (coach, displayName) ->
                val note = record.coachNotes[coach.id]?.trim().orEmpty()
                if (note.isNotEmpty()) {
                    put(displayName, note)
                }
            }
        }

        val guests = record.guestPlayerNames
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        return PracticeAttendanceImportResult(
            participatingPlayerIds = orderedPlayerIds,
            playerAttendances = playerAttendances,
            participatingCoachNames = participatingCoachNames,
            coachAttendances = coachAttendances,
            guestPlayerNames = guests
        )
    }

    /**
     * スタメン検討画面の候補選手リストに対して、出欠レコード参照による欠席判定・フィルタを行う。
     * - attendanceRecord が null の場合は従来通り全候補をそのまま返す。
     * - hideAbsent が true の場合、ABSENT 選手を候補から除外する。
     *   ただし既にスタメン配置済み（starterPlayerIds に含まれる）選手は警告表示のため残す。
     */
    fun filterLineupCandidates(
        candidates: List<Player>,
        attendanceRecord: AttendanceRecord?,
        hideAbsent: Boolean,
        starterPlayerIds: Set<Long> = emptySet()
    ): LineupAttendanceFilterResult {
        if (attendanceRecord == null) {
            return LineupAttendanceFilterResult(
                visiblePlayers = candidates,
                absentPlayerIds = emptySet(),
                playerNotes = emptyMap()
            )
        }
        val absentIds = attendanceRecord.playerStatuses
            .filterValues { it == AttendanceStatus.ABSENT }
            .keys
        val notes = attendanceRecord.playerNotes
            .mapValues { it.value.trim() }
            .filterValues { it.isNotEmpty() }
        val visible = if (hideAbsent) {
            candidates.filter { it.id !in absentIds || it.id in starterPlayerIds }
        } else {
            candidates
        }
        return LineupAttendanceFilterResult(
            visiblePlayers = visible,
            absentPlayerIds = absentIds,
            playerNotes = notes
        )
    }

    /** 指定選手が出欠レコード上で欠席（ABSENT）かどうか */
    fun isAbsent(playerId: Long, record: AttendanceRecord?): Boolean {
        return record?.playerStatuses?.get(playerId) == AttendanceStatus.ABSENT
    }

    /**
     * 出欠状況を LINE 等で共有するためのプレーンテキストを生成する。
     */
    fun buildShareText(
        date: String,
        title: String,
        players: List<Player>,
        playerStatuses: Map<Long, AttendanceStatus>,
        playerNotes: Map<Long, String>,
        coaches: List<Coach>,
        coachStatuses: Map<Long, AttendanceStatus>,
        coachNotes: Map<Long, String>,
        guestPlayerNames: List<String> = emptyList()
    ): String {
        val sb = StringBuilder()
        val headerTitle = title.trim().ifEmpty { "出欠状況" }
        sb.appendLine("【出欠状況】$date $headerTitle")

        fun formatPlayer(p: Player): String {
            val note = playerNotes[p.id]?.trim().orEmpty()
            return if (note.isNotEmpty()) "${p.name}（$note）" else p.name
        }

        val presentPlayers = players.filter { (playerStatuses[it.id] ?: AttendanceStatus.UNDECIDED) == AttendanceStatus.PRESENT }
        val absentPlayers = players.filter { (playerStatuses[it.id] ?: AttendanceStatus.UNDECIDED) == AttendanceStatus.ABSENT }
        val undecidedPlayers = players.filter { (playerStatuses[it.id] ?: AttendanceStatus.UNDECIDED) == AttendanceStatus.UNDECIDED }

        sb.appendLine()
        sb.appendLine("■ 選手（参加 ${presentPlayers.size} / 欠席 ${absentPlayers.size} / 未回答 ${undecidedPlayers.size}）")
        if (presentPlayers.isNotEmpty()) {
            sb.appendLine("参加: ${presentPlayers.joinToString("、", transform = ::formatPlayer)}")
        }
        if (absentPlayers.isNotEmpty()) {
            sb.appendLine("欠席: ${absentPlayers.joinToString("、", transform = ::formatPlayer)}")
        }
        if (undecidedPlayers.isNotEmpty()) {
            sb.appendLine("未回答: ${undecidedPlayers.joinToString("、", transform = ::formatPlayer)}")
        }

        val cleanedGuests = guestPlayerNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanedGuests.isNotEmpty()) {
            sb.appendLine("体験・ゲスト（${cleanedGuests.size}名）: ${cleanedGuests.joinToString("、")}")
        }

        val presentCoaches = coaches.filter { (coachStatuses[it.id] ?: AttendanceStatus.UNDECIDED) == AttendanceStatus.PRESENT }
        val absentCoaches = coaches.filter { (coachStatuses[it.id] ?: AttendanceStatus.UNDECIDED) == AttendanceStatus.ABSENT }
        val undecidedCoaches = coaches.filter { (coachStatuses[it.id] ?: AttendanceStatus.UNDECIDED) == AttendanceStatus.UNDECIDED }
        if (coaches.isNotEmpty()) {
            fun formatCoach(c: Coach): String {
                val note = coachNotes[c.id]?.trim().orEmpty()
                return if (note.isNotEmpty()) "${c.name}（$note）" else c.name
            }
            sb.appendLine()
            sb.appendLine("■ 指導者（参加 ${presentCoaches.size} / 欠席 ${absentCoaches.size} / 未回答 ${undecidedCoaches.size}）")
            if (presentCoaches.isNotEmpty()) {
                sb.appendLine("参加: ${presentCoaches.joinToString("、", transform = ::formatCoach)}")
            }
            if (absentCoaches.isNotEmpty()) {
                sb.appendLine("欠席: ${absentCoaches.joinToString("、", transform = ::formatCoach)}")
            }
            if (undecidedCoaches.isNotEmpty()) {
                sb.appendLine("未回答: ${undecidedCoaches.joinToString("、", transform = ::formatCoach)}")
            }
        }
        return sb.toString().trimEnd()
    }
}
