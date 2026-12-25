package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AttendanceStatsLogicTest {

    private val players = listOf(
        Player(1L, 1L, "山田 太郎", "やまだ たろう", 10, "右投右打", grade = "6年"),
        Player(2L, 1L, "佐藤 次郎", "さとう じろう", 1, "右投左打", grade = "5年"),
        Player(3L, 1L, "鈴木 三郎", "すずき さぶろう", 2, "左投左打", grade = "6年")
    )

    private val coaches = listOf(
        Coach(10L, 1L, "高橋 監督", role = "監督"),
        Coach(11L, 1L, "田中 コーチ", role = "コーチ")
    )

    private val records = listOf(
        AttendanceRecord(
            id = 1L,
            teamId = 1L,
            date = "2026-11-28",
            title = "午前練習",
            playerStatuses = mapOf(
                1L to AttendanceStatus.PRESENT,
                2L to AttendanceStatus.ABSENT,
                3L to AttendanceStatus.UNDECIDED
            ),
            coachStatuses = mapOf(
                10L to AttendanceStatus.PRESENT,
                11L to AttendanceStatus.UNDECIDED
            )
        ),
        AttendanceRecord(
            id = 2L,
            teamId = 1L,
            date = "2026-11-29",
            title = "練習試合",
            playerStatuses = mapOf(
                1L to AttendanceStatus.PRESENT,
                2L to AttendanceStatus.PRESENT,
                3L to AttendanceStatus.ABSENT
            ),
            coachStatuses = mapOf(
                10L to AttendanceStatus.ABSENT,
                11L to AttendanceStatus.PRESENT
            )
        ),
        AttendanceRecord(
            id = 3L,
            teamId = 1L,
            date = "2026-12-05",
            title = "大会",
            playerStatuses = mapOf(
                1L to AttendanceStatus.PRESENT,
                2L to AttendanceStatus.ABSENT,
                3L to AttendanceStatus.PRESENT
            ),
            coachStatuses = mapOf(
                10L to AttendanceStatus.PRESENT
            )
        )
    )

    @Test
    fun calcAttendanceRate_excludesUndecidedFromDenominator() {
        assertNull(AttendanceStatsLogic.calcAttendanceRate(0, 0))
        assertEquals(0.75f, AttendanceStatsLogic.calcAttendanceRate(3, 1)!!, 0.0001f)
        assertEquals("75%", AttendanceStatsLogic.formatRatePercent(0.75f))
        assertEquals("-", AttendanceStatsLogic.formatRatePercent(null))
    }

    @Test
    fun buildOverview_aggregatesPlayerAndCoachRatesCorrectly() {
        val overview = AttendanceStatsLogic.buildOverview(
            records = records,
            players = players,
            coaches = coaches,
            seasonPlayers = emptyList(),
            seasonCoaches = emptyList(),
            fallbackSeasonId = null
        )

        assertEquals(3, overview.eventCount)
        // 選手: 参加 6回 (1:3, 2:1, 3:1? 確認: 11/28=1, 11/29=2, 12/05=2 -> 計5回), 欠席 3回, 未定 1回 -> 5 / 8 = 0.625
        assertEquals(5, overview.totalPlayerPresent)
        assertEquals(3, overview.totalPlayerAbsent)
        assertEquals(1, overview.totalPlayerUndecided)
        assertEquals(0.625f, overview.playerAverageRate!!, 0.0001f)

        // コーチ: 11/28(1P,0A), 11/29(1P,1A), 12/05(1P,0A) -> 3P / 4 = 0.75
        assertEquals(0.75f, overview.coachAverageRate!!, 0.0001f)
    }

    @Test
    fun buildEventTrendAndMonthlyTrend_orderedChronologically() {
        val eventTrend = AttendanceStatsLogic.buildEventTrend(
            records = records.reversed(),
            players = players,
            coaches = coaches,
            seasonPlayers = emptyList(),
            seasonCoaches = emptyList(),
            fallbackSeasonId = null
        )
        assertEquals(listOf("11/28", "11/29", "12/5"), eventTrend.map { it.label })
        assertEquals(0.5f, eventTrend[0].rate!!, 0.0001f) // 1 / (1 + 1), 未定は除外

        val monthlyTrend = AttendanceStatsLogic.buildMonthlyTrend(
            records = records,
            players = players,
            coaches = coaches,
            seasonPlayers = emptyList(),
            seasonCoaches = emptyList(),
            fallbackSeasonId = null
        )
        assertEquals(listOf("2026-11", "2026-12"), monthlyTrend.map { it.key })
        assertEquals(listOf("11月", "12月"), monthlyTrend.map { it.label })
        assertEquals(3, monthlyTrend[0].presentCount)
        assertEquals(2, monthlyTrend[0].absentCount)
        assertEquals(1, monthlyTrend[0].undecidedCount)
    }

    @Test
    fun buildPlayerStats_supportsSortOrders() {
        val byRateDesc = AttendanceStatsLogic.buildPlayerStats(
            records = records,
            players = players,
            seasonPlayers = emptyList(),
            fallbackSeasonId = null,
            sortOrder = AttendanceStatsLogic.MemberSortOrder.RATE_DESC
        )
        // 山田: 3P 0A (100%), 鈴木: 1P 1A 1U (50%), 佐藤: 1P 2A (33%)
        assertEquals(listOf(1L, 3L, 2L), byRateDesc.map { it.id })
        assertEquals(1.0f, byRateDesc[0].rate!!, 0.0001f)
        assertEquals(0.5f, byRateDesc[1].rate!!, 0.0001f)
        assertEquals(1f / 3f, byRateDesc[2].rate!!, 0.0001f)

        val byRoster = AttendanceStatsLogic.buildPlayerStats(
            records = records,
            players = players,
            seasonPlayers = emptyList(),
            fallbackSeasonId = null,
            sortOrder = AttendanceStatsLogic.MemberSortOrder.ROSTER
        )
        // 背番号順: 佐藤(#1), 鈴木(#2), 山田(#10)
        assertEquals(listOf(2L, 3L, 1L), byRoster.map { it.id })
    }

    @Test
    fun filterAttendanceRecordsByDivision_includeTeamWideIncludesEmptyDivisionRecords() {
        val divARec = AttendanceRecord(id = 1L, teamId = 1L, date = "2026-11-01", title = "A練習", divisionIds = listOf(100L))
        val divBRec = AttendanceRecord(id = 2L, teamId = 1L, date = "2026-11-02", title = "B練習", divisionIds = listOf(200L))
        val teamWideRec = AttendanceRecord(id = 3L, teamId = 1L, date = "2026-11-03", title = "全体練習", divisionIds = emptyList())
        val all = listOf(divARec, divBRec, teamWideRec)

        val strict = SeasonLogic.filterAttendanceRecordsByDivision(all, divisionId = 100L, includeTeamWide = false)
        assertEquals(listOf(1L), strict.map { it.id })

        val forCharts = SeasonLogic.filterAttendanceRecordsByDivision(all, divisionId = 100L, includeTeamWide = true)
        assertEquals(listOf(1L, 3L), forCharts.map { it.id })
    }

    @Test
    fun divisionFilter_excludesPlayerMovedToAnotherDivisionAcrossAllStatsMethods() {
        val seasonId = 10L
        val divA = 100L
        val divB = 200L

        // 山田(1L)は現在A部門、佐藤(2L)はA部門からB部門へ異動済み
        val seasonPlayers = listOf(
            SeasonPlayer(seasonId = seasonId, playerId = 1L, uniformNumber = 10, divisionIds = listOf(divA)),
            SeasonPlayer(seasonId = seasonId, playerId = 2L, uniformNumber = 1, divisionIds = listOf(divB))
        )
        // 異動前のA部門イベントとチーム全体イベントの両方に佐藤(2L)の記録が残っている
        val divRecords = listOf(
            AttendanceRecord(
                id = 11L,
                teamId = 1L,
                seasonId = seasonId,
                date = "2026-11-10",
                title = "A部門練習",
                divisionIds = listOf(divA),
                playerStatuses = mapOf(
                    1L to AttendanceStatus.PRESENT,
                    2L to AttendanceStatus.ABSENT
                )
            ),
            AttendanceRecord(
                id = 12L,
                teamId = 1L,
                seasonId = seasonId,
                date = "2026-11-15",
                title = "チーム全体練習",
                divisionIds = emptyList(),
                playerStatuses = mapOf(
                    1L to AttendanceStatus.PRESENT,
                    2L to AttendanceStatus.ABSENT
                )
            )
        )

        // selectedDivisionId = divA 指定時は現在A部門所属の山田(1L)のみ集計され、B部門の佐藤(2L)は除外される
        val overviewA = AttendanceStatsLogic.buildOverview(
            records = divRecords,
            players = players.take(2),
            coaches = emptyList(),
            seasonPlayers = seasonPlayers,
            seasonCoaches = emptyList(),
            fallbackSeasonId = seasonId,
            selectedDivisionId = divA
        )
        assertEquals(2, overviewA.totalPlayerPresent)
        assertEquals(0, overviewA.totalPlayerAbsent)
        assertEquals(1.0f, overviewA.playerAverageRate!!, 0.0001f)

        val eventTrendA = AttendanceStatsLogic.buildEventTrend(
            records = divRecords,
            players = players.take(2),
            coaches = emptyList(),
            seasonPlayers = seasonPlayers,
            seasonCoaches = emptyList(),
            fallbackSeasonId = seasonId,
            selectedDivisionId = divA
        )
        assertEquals(listOf(1, 1), eventTrendA.map { it.presentCount })
        assertEquals(listOf(0, 0), eventTrendA.map { it.absentCount })

        val monthlyTrendA = AttendanceStatsLogic.buildMonthlyTrend(
            records = divRecords,
            players = players.take(2),
            coaches = emptyList(),
            seasonPlayers = seasonPlayers,
            seasonCoaches = emptyList(),
            fallbackSeasonId = seasonId,
            selectedDivisionId = divA
        )
        assertEquals(1, monthlyTrendA.size)
        assertEquals(2, monthlyTrendA[0].presentCount)
        assertEquals(0, monthlyTrendA[0].absentCount)

        val playerStatsA = AttendanceStatsLogic.buildPlayerStats(
            records = divRecords,
            players = players.take(2),
            seasonPlayers = seasonPlayers,
            fallbackSeasonId = seasonId,
            selectedDivisionId = divA
        )
        assertEquals(listOf(1L), playerStatsA.map { it.id })

        // selectedDivisionId == null（全部門）時は従来通り記録済み選手のフォールバック復帰が行われる
        val playerStatsAll = AttendanceStatsLogic.buildPlayerStats(
            records = divRecords,
            players = players.take(2),
            seasonPlayers = seasonPlayers,
            fallbackSeasonId = seasonId,
            selectedDivisionId = null
        )
        assertEquals(setOf(1L, 2L), playerStatsAll.map { it.id }.toSet())

        // 全部門時でも overview と playerStats の出席・欠席合計が完全一致する
        val overviewAll = AttendanceStatsLogic.buildOverview(
            records = divRecords,
            players = players.take(2),
            coaches = emptyList(),
            seasonPlayers = seasonPlayers,
            seasonCoaches = emptyList(),
            fallbackSeasonId = seasonId,
            selectedDivisionId = null
        )
        assertEquals(overviewAll.totalPlayerPresent, playerStatsAll.sumOf { it.presentCount })
        assertEquals(overviewAll.totalPlayerAbsent, playerStatsAll.sumOf { it.absentCount })
    }

    @Test
    fun formatRatePercent_andBuildCoachStats_coverEmptySortAndFallbackCoach() {
        assertEquals("-", AttendanceStatsLogic.formatRatePercent(null))
        assertEquals("0%", AttendanceStatsLogic.formatRatePercent(0f))
        assertEquals("100%", AttendanceStatsLogic.formatRatePercent(1f))
        assertEquals("76%", AttendanceStatsLogic.formatRatePercent(0.756f))

        assertEquals(
            emptyList<AttendanceStatsLogic.MemberAttendanceStat>(),
            AttendanceStatsLogic.buildCoachStats(emptyList(), emptyList(), emptyList(), null)
        )

        val c1 = Coach(1L, 1L, "監督A", role = "監督", label = "6年")
        val c2 = Coach(2L, 1L, "コーチB", role = "コーチ", label = "4年")
        val c3 = Coach(3L, 1L, "卒業コーチC", role = "コーチ", label = "OB", isActive = false)
        val records = listOf(
            AttendanceRecord(
                id = 1L,
                teamId = 1L,
                date = "2026-05-01",
                coachStatuses = mapOf(
                    1L to AttendanceStatus.PRESENT,
                    2L to AttendanceStatus.ABSENT,
                    3L to AttendanceStatus.PRESENT
                )
            ),
            AttendanceRecord(
                id = 2L,
                teamId = 1L,
                date = "2026-05-08",
                coachStatuses = mapOf(
                    1L to AttendanceStatus.ABSENT,
                    2L to AttendanceStatus.ABSENT
                )
            )
        )

        val desc = AttendanceStatsLogic.buildCoachStats(
            records = records,
            coaches = listOf(c1, c2, c3),
            seasonCoaches = emptyList(),
            fallbackSeasonId = null,
            sortOrder = AttendanceStatsLogic.MemberSortOrder.RATE_DESC
        )
        // c3 (100%) > c1 (50%) > c2 (0%)
        assertEquals(listOf(3L, 1L, 2L), desc.map { it.id })
        assertEquals("監督 6年", desc.first { it.id == 1L }.subLabel)

        val asc = AttendanceStatsLogic.buildCoachStats(
            records = records,
            coaches = listOf(c1, c2, c3),
            seasonCoaches = emptyList(),
            fallbackSeasonId = null,
            sortOrder = AttendanceStatsLogic.MemberSortOrder.RATE_ASC
        )
        assertEquals(listOf(2L, 1L, 3L), asc.map { it.id })

        val roster = AttendanceStatsLogic.buildCoachStats(
            records = records,
            coaches = listOf(c1, c2, c3),
            seasonCoaches = emptyList(),
            fallbackSeasonId = null,
            sortOrder = AttendanceStatsLogic.MemberSortOrder.ROSTER
        )
        assertEquals(listOf(1L, 2L, 3L), roster.map { it.id })
    }
}
