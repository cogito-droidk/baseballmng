package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AttendanceLogicTest {

    private val samplePlayers = listOf(
        Player(1L, 1L, "山田 太郎", "やまだ", 1, "右投右打", "ピッチャー", "6年", divisionIds = listOf(10L)),
        Player(2L, 1L, "佐藤 次郎", "さとう", 2, "右投左打", "キャッチャー", "5年", divisionIds = listOf(10L, 20L)),
        Player(3L, 1L, "鈴木 三郎", "すずき", 3, "左投左打", "ファースト", "4年", divisionIds = listOf(20L)),
        Player(4L, 1L, "仮 選手", "かり", -1, "右投右打", "控え", "", isTemporary = true)
    )

    private val sampleCoaches = listOf(
        Coach(101L, 1L, "高橋監督", "監督", "6年父"),
        Coach(102L, 1L, "田中コーチ", "コーチ", "4年父"),
        Coach(103L, 1L, "伊藤コーチ", "コーチ", "OB", isActive = false)
    )

    @Test
    fun toPracticeImportResult_convertsPresentPlayersCoachesNotesAndGuests() {
        val record = AttendanceRecord(
            id = 1L,
            teamId = 1L,
            date = "2026-05-10",
            title = "午前練習",
            playerStatuses = mapOf(
                1L to AttendanceStatus.PRESENT,
                2L to AttendanceStatus.ABSENT,
                3L to AttendanceStatus.PRESENT
            ),
            playerNotes = mapOf(
                1L to " 10:00〜 ",
                2L to "体調不良", // ABSENT なので練習メニューの参加メモには含めない
                3L to "   "     // 空白のみは除外
            ),
            coachStatuses = mapOf(
                101L to AttendanceStatus.PRESENT,
                102L to AttendanceStatus.UNDECIDED,
                999L to AttendanceStatus.PRESENT // マスタに存在しないIDは無視
            ),
            coachNotes = mapOf(
                101L to "〜12:00早退",
                102L to "調整中"
            ),
            guestPlayerNames = listOf(" 体験 花子 ", "", "体験 花子", "体験 健太")
        )

        val result = AttendanceLogic.toPracticeImportResult(
            record = record,
            teamCoaches = sampleCoaches,
            teamPlayers = samplePlayers
        )

        assertEquals(listOf(1L, 3L), result.participatingPlayerIds)
        assertEquals(mapOf(1L to "10:00〜"), result.playerAttendances)
        assertEquals(listOf("高橋監督"), result.participatingCoachNames)
        assertEquals(mapOf("高橋監督" to "〜12:00早退"), result.coachAttendances)
        assertEquals(listOf("体験 花子", "体験 健太"), result.guestPlayerNames)
    }

    @Test
    fun filterLineupCandidates_returnsAllWhenNoAttendanceSelected() {
        val candidates = samplePlayers.take(3)
        val result = AttendanceLogic.filterLineupCandidates(
            candidates = candidates,
            attendanceRecord = null,
            hideAbsent = true
        )

        assertEquals(candidates, result.visiblePlayers)
        assertTrue(result.absentPlayerIds.isEmpty())
        assertTrue(result.playerNotes.isEmpty())
    }

    @Test
    fun filterLineupCandidates_flagsAndOptionallyHidesAbsentPlayers() {
        val candidates = samplePlayers.take(3)
        val record = AttendanceRecord(
            id = 2L,
            teamId = 1L,
            date = "2026-05-10",
            title = "市民大会 1回戦",
            playerStatuses = mapOf(
                1L to AttendanceStatus.PRESENT,
                2L to AttendanceStatus.ABSENT,
                3L to AttendanceStatus.UNDECIDED
            ),
            playerNotes = mapOf(1L to "10:00〜")
        )

        // hideAbsent = false: 全員表示＋欠席IDのみマーク
        val shown = AttendanceLogic.filterLineupCandidates(
            candidates = candidates,
            attendanceRecord = record,
            hideAbsent = false
        )
        assertEquals(listOf(1L, 2L, 3L), shown.visiblePlayers.map { it.id })
        assertEquals(setOf(2L), shown.absentPlayerIds)
        assertEquals(mapOf(1L to "10:00〜"), shown.playerNotes)

        // hideAbsent = true: 欠席者を候補から隠す
        val hidden = AttendanceLogic.filterLineupCandidates(
            candidates = candidates,
            attendanceRecord = record,
            hideAbsent = true
        )
        assertEquals(listOf(1L, 3L), hidden.visiblePlayers.map { it.id })
        assertEquals(setOf(2L), hidden.absentPlayerIds)

        // ただし既にスタメン配置済みの欠席選手は警告維持のため残す
        val keepStarter = AttendanceLogic.filterLineupCandidates(
            candidates = candidates,
            attendanceRecord = record,
            hideAbsent = true,
            starterPlayerIds = setOf(2L)
        )
        assertEquals(listOf(1L, 2L, 3L), keepStarter.visiblePlayers.map { it.id })
        assertTrue(AttendanceLogic.isAbsent(2L, record))
        assertFalse(AttendanceLogic.isAbsent(1L, record))
    }

    @Test
    fun resolveEligiblePlayersAndCoaches_excludesInactiveGraduatedAndFiltersByDivision() {
        val seasonPlayers = listOf(
            SeasonPlayer(seasonId = 50L, playerId = 1L, uniformNumber = 1, grade = "6年", isActive = false, divisionIds = listOf(10L)),
            SeasonPlayer(seasonId = 50L, playerId = 2L, uniformNumber = 2, grade = "6年", isActive = true, divisionIds = listOf(10L)),
            SeasonPlayer(seasonId = 50L, playerId = 3L, uniformNumber = 3, grade = "5年", isActive = true, divisionIds = listOf(20L))
        )
        val seasonCoaches = listOf(
            SeasonCoach(seasonId = 50L, coachId = 101L, role = "監督", label = "OB", isActive = false),
            SeasonCoach(seasonId = 50L, coachId = 102L, role = "コーチ", label = "5年父", isActive = true),
            SeasonCoach(seasonId = 50L, coachId = 103L, role = "コーチ", label = "OB", isActive = false)
        )

        val eligibleAll = AttendanceLogic.resolveEligiblePlayers(
            players = samplePlayers,
            seasonPlayers = seasonPlayers,
            teamId = 1L,
            seasonId = 50L
        )
        assertEquals(listOf(2L, 3L), eligibleAll.map { it.id })

        val eligibleDiv10 = AttendanceLogic.resolveEligiblePlayers(
            players = samplePlayers,
            seasonPlayers = seasonPlayers,
            teamId = 1L,
            seasonId = 50L,
            divisionIds = listOf(10L)
        )
        assertEquals(listOf(2L), eligibleDiv10.map { it.id })

        val eligibleCoaches = AttendanceLogic.resolveEligibleCoaches(
            coaches = sampleCoaches,
            seasonCoaches = seasonCoaches,
            teamId = 1L,
            seasonId = 50L
        )
        assertEquals(listOf(102L), eligibleCoaches.map { it.id })
    }

    @Test
    fun sortRecordsForPicker_prioritizesSameDateMultipleEvents() {
        val records = listOf(
            AttendanceRecord(id = 1L, teamId = 1L, date = "2026-05-12", title = "未来イベント", updatedAt = 100L),
            AttendanceRecord(id = 2L, teamId = 1L, date = "2026-05-10", title = "午前練習", updatedAt = 200L),
            AttendanceRecord(id = 3L, teamId = 1L, date = "2026-05-10", title = "午後Aチーム試合", updatedAt = 300L),
            AttendanceRecord(id = 4L, teamId = 1L, date = "2026-05-03", title = "先週練習", updatedAt = 400L)
        )

        val sorted = AttendanceLogic.sortRecordsForPicker(records, targetDate = "2026-05-10")
        assertEquals(listOf(3L, 2L, 1L, 4L), sorted.map { it.id })
    }

    @Test
    fun todayDateString_formatsUsingCalendar() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 3)
        }
        assertEquals("2026-05-03", AttendanceLogic.todayDateString(cal))
    }

    @Test
    fun backupCodec_preservesAttendanceRecordsAndSupportsLegacyJson() {
        val record = AttendanceRecord(
            id = 10L,
            teamId = 1L,
            seasonId = 50L,
            divisionIds = listOf(10L),
            date = "2026-05-10",
            title = "午前練習",
            playerStatuses = mapOf(1L to AttendanceStatus.PRESENT),
            playerNotes = mapOf(1L to "10:00〜"),
            coachStatuses = mapOf(101L to AttendanceStatus.PRESENT),
            guestPlayerNames = listOf("体験 太郎")
        )
        val encoded = BackupCodec.encode(AppBackupData(attendanceRecords = listOf(record)))
        val decoded = BackupCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(listOf(record), decoded?.attendanceRecords)

        // attendanceRecords を含まない旧バックアップJSONでも後方互換でデコード可能
        val legacyJson = """{"formatVersion":1,"exportedAt":1700000000000,"teams":[]}"""
        val decodedLegacy = BackupCodec.decode(legacyJson)
        assertNotNull(decodedLegacy)
        assertTrue(decodedLegacy!!.attendanceRecords.isEmpty())
    }

    @Test
    fun toPracticeImportResult_preservesBothSameNameCoachesAndTheirNotes() {
        val coaches = listOf(
            Coach(201L, 1L, "田中コーチ", "コーチ", "6年父"),
            Coach(202L, 1L, "田中コーチ", "コーチ", "4年父")
        )
        val record = AttendanceRecord(
            id = 20L,
            teamId = 1L,
            date = "2026-05-15",
            title = "午前練習",
            coachStatuses = mapOf(
                201L to AttendanceStatus.PRESENT,
                202L to AttendanceStatus.PRESENT
            ),
            coachNotes = mapOf(
                201L to "10:00〜参加",
                202L to "〜12:00早退"
            )
        )

        val result = AttendanceLogic.toPracticeImportResult(
            record = record,
            teamCoaches = coaches,
            teamPlayers = emptyList()
        )

        assertEquals(2, result.participatingCoachNames.size)
        assertEquals(2, result.participatingCoachNames.distinct().size)
        assertEquals(listOf("田中コーチ (6年父)", "田中コーチ (4年父)"), result.participatingCoachNames)
        assertEquals(2, result.coachAttendances.size)
        assertEquals("10:00〜参加", result.coachAttendances["田中コーチ (6年父)"])
        assertEquals("〜12:00早退", result.coachAttendances["田中コーチ (4年父)"])
    }

    @Test
    fun toPracticeImportResult_deduplicatesUniqueNameCollidingWithHintedCoachName() {
        val coaches = listOf(
            Coach(301L, 1L, "田中", "コーチ", "Aチーム"),
            Coach(302L, 1L, "田中", "コーチ", "Bチーム"),
            Coach(303L, 1L, "田中 (Aチーム)", "コーチ", "")
        )
        val record = AttendanceRecord(
            id = 21L,
            teamId = 1L,
            date = "2026-05-16",
            title = "午後練習",
            coachStatuses = mapOf(
                301L to AttendanceStatus.PRESENT,
                302L to AttendanceStatus.PRESENT,
                303L to AttendanceStatus.PRESENT
            )
        )

        val result = AttendanceLogic.toPracticeImportResult(
            record = record,
            teamCoaches = coaches,
            teamPlayers = emptyList()
        )

        assertEquals(3, result.participatingCoachNames.size)
        assertEquals(3, result.participatingCoachNames.distinct().size)
        assertEquals(
            listOf("田中 (Aチーム)", "田中 (Bチーム)", "田中 (Aチーム) #2"),
            result.participatingCoachNames
        )
    }

    @Test
    fun toPracticeImportResult_filtersOutHiddenMembersWhenEligibleIdsProvided() {
        val players = listOf(
            Player(1L, 1L, "A所属選手", "", 1, ""),
            Player(2L, 1L, "B異動済み選手", "", 2, "")
        )
        val coaches = listOf(
            Coach(10L, 1L, "在籍コーチ", "コーチ"),
            Coach(20L, 1L, "退団コーチ", "コーチ")
        )
        val record = AttendanceRecord(
            id = 30L,
            teamId = 1L,
            date = "2026-06-01",
            title = "A部門練習",
            playerStatuses = mapOf(1L to AttendanceStatus.PRESENT, 2L to AttendanceStatus.PRESENT, 99L to AttendanceStatus.PRESENT),
            coachStatuses = mapOf(10L to AttendanceStatus.PRESENT, 20L to AttendanceStatus.PRESENT)
        )

        val result = AttendanceLogic.toPracticeImportResult(
            record = record,
            teamCoaches = coaches,
            teamPlayers = players,
            eligiblePlayerIds = setOf(1L),
            eligibleCoachIds = setOf(10L)
        )

        assertEquals(listOf(1L), result.participatingPlayerIds)
        assertEquals(listOf("在籍コーチ"), result.participatingCoachNames)
    }

    @Test
    fun nextStatus_cyclesUndecidedPresentAbsent() {
        assertEquals(AttendanceStatus.PRESENT, AttendanceLogic.nextStatus(AttendanceStatus.UNDECIDED))
        assertEquals(AttendanceStatus.ABSENT, AttendanceLogic.nextStatus(AttendanceStatus.PRESENT))
        assertEquals(AttendanceStatus.UNDECIDED, AttendanceLogic.nextStatus(AttendanceStatus.ABSENT))
    }

    @Test
    fun summarizePlayersAndCoaches_andIsAbsent_coverEligibleAndFallbackPaths() {
        val p1 = Player(1L, 1L, "太郎", "たろう", 1, "右投右打", grade = "6年")
        val p2 = Player(2L, 1L, "次郎", "じろう", 2, "右投右打", grade = "5年")
        val p3 = Player(3L, 1L, "三郎", "さぶろう", 3, "右投右打", grade = "4年")
        val c1 = Coach(10L, 1L, "監督A", role = "監督")
        val c2 = Coach(11L, 1L, "コーチB", role = "コーチ")

        val record = AttendanceRecord(
            id = 1L,
            teamId = 1L,
            date = "2026-05-01",
            playerStatuses = mapOf(1L to AttendanceStatus.PRESENT, 2L to AttendanceStatus.ABSENT),
            coachStatuses = mapOf(10L to AttendanceStatus.PRESENT)
        )

        // eligible 指定あり: 未登録メンバーを UNDECIDED として集計
        val playerWithEligible = AttendanceLogic.summarizePlayers(record, listOf(p1, p2, p3))
        assertEquals(1, playerWithEligible.presentCount)
        assertEquals(1, playerWithEligible.absentCount)
        assertEquals(1, playerWithEligible.undecidedCount)
        assertEquals(3, playerWithEligible.totalCount)

        // eligible 未指定: 保存済みマップのみ集計
        val playerFallback = AttendanceLogic.summarizePlayers(record)
        assertEquals(1, playerFallback.presentCount)
        assertEquals(1, playerFallback.absentCount)
        assertEquals(0, playerFallback.undecidedCount)
        assertEquals(2, playerFallback.totalCount)

        val coachWithEligible = AttendanceLogic.summarizeCoaches(record, listOf(c1, c2))
        assertEquals(1, coachWithEligible.presentCount)
        assertEquals(0, coachWithEligible.absentCount)
        assertEquals(1, coachWithEligible.undecidedCount)

        val coachFallback = AttendanceLogic.summarizeCoaches(record)
        assertEquals(1, coachFallback.presentCount)
        assertEquals(0, coachFallback.undecidedCount)

        // isAbsent 判定
        assertFalse(AttendanceLogic.isAbsent(2L, null))
        assertTrue(AttendanceLogic.isAbsent(2L, record))
        assertFalse(AttendanceLogic.isAbsent(1L, record))
        assertFalse(AttendanceLogic.isAbsent(3L, record))
    }

    @Test
    fun resolveEligibleMembers_treatsUnregisteredInSeasonAsInactive() {
        val activePlayer = Player(1L, 1L, "登録済み", "", 1, "右投右打", isActive = true)
        val unregisteredPlayer = Player(2L, 1L, "未登録", "", 2, "右投右打", isActive = true)
        val sp = SeasonPlayer(seasonId = 10L, playerId = 1L, uniformNumber = 1, isActive = true)

        val eligibleWithSeason = AttendanceLogic.resolveEligiblePlayers(
            players = listOf(activePlayer, unregisteredPlayer),
            seasonPlayers = listOf(sp),
            teamId = 1L,
            seasonId = 10L
        )
        assertEquals(listOf(1L), eligibleWithSeason.map { it.id })

        val eligibleWithoutSeason = AttendanceLogic.resolveEligiblePlayers(
            players = listOf(activePlayer, unregisteredPlayer),
            seasonPlayers = listOf(sp),
            teamId = 1L,
            seasonId = null
        )
        assertEquals(listOf(1L, 2L), eligibleWithoutSeason.map { it.id })

        val activeCoach = Coach(101L, 1L, "登録コーチ", "監督", isActive = true)
        val unregisteredCoach = Coach(102L, 1L, "未登録コーチ", "コーチ", isActive = true)
        val sc = SeasonCoach(seasonId = 10L, coachId = 101L, isActive = true)

        assertEquals(
            listOf(101L),
            AttendanceLogic.resolveEligibleCoaches(listOf(activeCoach, unregisteredCoach), listOf(sc), 1L, 10L).map { it.id }
        )
        assertEquals(
            listOf(101L, 102L),
            AttendanceLogic.resolveEligibleCoaches(listOf(activeCoach, unregisteredCoach), listOf(sc), 1L, null).map { it.id }
        )
    }

    @Test
    fun resolveEffectivePlayers_includesFallbackRespondedNonTemporaryOnlyWhenEnabled() {
        val pEligible = Player(1L, 1L, "対象", "", 1, "右投右打", isTemporary = false)
        val pOutResponded = Player(2L, 1L, "対象外回答済", "", 2, "右投右打", isTemporary = false)
        val pTemp = Player(3L, 1L, "体験", "", 3, "右投右打", isTemporary = true)
        val record = AttendanceRecord(
            id = 50L,
            teamId = 1L,
            date = "2026-07-01",
            playerStatuses = mapOf(
                1L to AttendanceStatus.PRESENT,
                2L to AttendanceStatus.ABSENT,
                3L to AttendanceStatus.PRESENT
            )
        )
        val map = listOf(pEligible, pOutResponded, pTemp).associateBy { it.id }
        val withFallback = AttendanceLogic.resolveEffectivePlayers(record, listOf(pEligible), map, includeFallbackResponded = true)
        assertEquals(listOf(1L, 2L), withFallback.map { it.id })

        val summary = AttendanceLogic.summarizePlayers(record, listOf(pEligible), map, includeFallbackResponded = true)
        assertEquals(1, summary.presentCount)
        assertEquals(1, summary.absentCount)
        assertEquals(0, summary.undecidedCount)
    }
}
