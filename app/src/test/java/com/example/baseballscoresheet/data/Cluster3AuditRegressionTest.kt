package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.attendance.AttendanceChartsImageExporter
import com.example.baseballscoresheet.ui.dispatch.DispatchImageExporter
import com.example.baseballscoresheet.ui.practice.calculatePracticeItemDurationMinutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cluster 3（出欠・調整さんCSV・配車・練習計画/ローテ/分析/PDF・ドリル）監査13件の回帰テスト。
 */
class Cluster3AuditRegressionTest {

    // 3. PracticeAnalyticsCalculator: ステーションありローテーションでも rounds / rest を反映し PracticeUtils と一致
    @Test
    fun practiceAnalytics_rotationWithStations_matchesPracticeUtilsDuration() {
        val rotItem = PracticeItem(
            id = "1",
            title = "打撃ローテ",
            category = "打撃",
            durationMinutes = 15,
            type = PracticeItemType.ROTATION,
            rounds = 3,
            restBetweenRoundsMinutes = 5,
            stations = listOf(
                RotationStation(id = "10", title = "ティー打撃"),
                RotationStation(id = "11", title = "マシン打撃")
            )
        )
        val plan = PracticePlan(
            id = 100L,
            teamId = 1L,
            date = "2026-12-23",
            title = "練習",
            startTime = "09:00",
            endTime = "10:00",
            location = "グラウンド",
            items = listOf(rotItem)
        )
        val expectedTotal = calculatePracticeItemDurationMinutes(rotItem) // (15+5)*3 = 60
        val analytics = PracticeAnalyticsCalculator.calculate(
            plans = listOf(plan),
            scope = PracticeAnalyticsScope.ALL_EXPANDED,
            period = PracticeAnalyticsPeriod.ALL
        )
        val actualTotal = analytics.categoryDistributions.sumOf { it.totalMinutes }
        assertEquals(expectedTotal, actualTotal)
    }

    // 4. ChouseisanCsvImporter: teamId分離・SHORT_DATE_SLASH_REGEX・降順年跨ぎ・注釈付き記号・UNDECIDED上書き防止
    @Test
    fun chouseisanCsvImporter_auditFixes() {
        val players = listOf(Player(1L, 1L, "山田太郎", "", 1, "右投右打"))
        val otherTeamRecord = AttendanceRecord(
            id = 99L,
            teamId = 2L,
            date = "2026-12-20",
            title = "練習",
            playerStatuses = mapOf(1L to AttendanceStatus.PRESENT)
        )
        val csv = "日程,山田太郎\n12/20 練習,○(早退)\n1/10 練習,△(午前のみ)\n"
        val parsed = ChouseisanCsvImporter.parseCsv(
            bytes = csv.toByteArray(Charsets.UTF_8),
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = emptyList(),
            existingRecords = listOf(otherTeamRecord),
            teamId = 1L
        )
        assertEquals(2, parsed.events.size)
        // teamId が異なる既存レコードに誤マッチしないこと
        assertNull(parsed.events[0].matchedExistingRecordId)
        // 12月 -> 1月 の年跨ぎ
        assertEquals("2026-12-20", parsed.events[0].date)
        assertEquals("2027-01-10", parsed.events[1].date)
        // 注釈付き記号の認識
        assertEquals(AttendanceStatus.PRESENT, ChouseisanCsvImporter.parseStatusSymbol("○(早退)"))
        assertEquals(AttendanceStatus.PRESENT, ChouseisanCsvImporter.parseStatusSymbol("△(午前のみ)"))
        assertTrue(ChouseisanCsvImporter.isTriangleSymbol("△(午前のみ)"))

        // UNDECIDED が確定済み PRESENT を上書きしないこと
        val existingMyRecord = AttendanceRecord(
            id = 10L,
            teamId = 1L,
            date = "2026-12-20",
            title = "練習",
            playerStatuses = mapOf(1L to AttendanceStatus.PRESENT)
        )
        val undecidedCsv = "日程,山田太郎\n12/20 練習,-\n"
        val undecidedParsed = ChouseisanCsvImporter.parseCsv(
            bytes = undecidedCsv.toByteArray(Charsets.UTF_8),
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = emptyList(),
            existingRecords = listOf(existingMyRecord),
            teamId = 1L
        )
        val saved = ChouseisanCsvImporter.buildRecordsToSave(
            parseResult = undecidedParsed,
            selectedEventIndices = setOf(0),
            memberMappings = mapOf(0 to ChouseisanCsvImporter.MemberMapping.PlayerTarget(1L)),
            teamId = 1L,
            seasonId = null,
            divisionIds = emptyList(),
            existingRecords = listOf(existingMyRecord)
        )
        assertEquals(AttendanceStatus.PRESENT, saved.first().playerStatuses[1L])
    }

    // 5. ImageExporter Bitmap上限ガードスケール計算
    @Test
    fun imageExporters_computeSafeBitmapScaleClampsLargeImages() {
        assertEquals(1f, AttendanceChartsImageExporter.computeSafeBitmapScale(1080, 1200), 0.001f)
        assertTrue(AttendanceChartsImageExporter.computeSafeBitmapScale(1080, 20000) < 1f)
        assertEquals(1f, DispatchImageExporter.computeSafeBitmapScale(1080, 1200), 0.001f)
        assertTrue(DispatchImageExporter.computeSafeBitmapScale(1080, 20000) < 1f)
    }

    // 6. DispatchLogic: autoAssignPlayers で配車済み選手を selfArrivalPlayerIds から自動除外
    @Test
    fun dispatchLogic_autoAssignExcludesAssignedPlayersFromSelfArrival() {
        val assign = VehicleAssignment(
            vehicleId = 1L,
            vehicleName = "A車",
            driverName = "運転手",
            playerIds = listOf(10L)
        )
        val res = DispatchLogic.autoAssignPlayers(
            assignments = listOf(assign),
            participatingPlayerIds = listOf(10L, 11L),
            selfArrivalPlayerIds = listOf(10L, 11L),
            playersById = emptyMap(),
            vehiclesById = emptyMap(),
            mode = DispatchLogic.AutoAssignMode.GRADE_BALANCED_RANDOM
        )
        assertFalse(10L in res.sanitizedSelfArrivalPlayerIds)
        assertTrue(11L in res.sanitizedSelfArrivalPlayerIds)
    }

    // --- Round 2 回帰テスト (Cluster 3: #13, #14, #15, #16) ---

    // R2-#13. ChouseisanCsvImporter: 「参加不可」「参加保留」等が PRESENT にならない
    @Test
    fun chouseisanCsvImporter_parseStatusSymbol_guardsNegationAndUndecided() {
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加不可"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加できません"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加できない"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加×"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("出席不可"))
        assertEquals(AttendanceStatus.UNDECIDED, ChouseisanCsvImporter.parseStatusSymbol("参加保留"))
        assertEquals(AttendanceStatus.UNDECIDED, ChouseisanCsvImporter.parseStatusSymbol("参加未定"))
        assertEquals(AttendanceStatus.UNDECIDED, ChouseisanCsvImporter.parseStatusSymbol("参加？"))
        assertEquals(AttendanceStatus.PRESENT, ChouseisanCsvImporter.parseStatusSymbol("参加"))
        assertEquals(AttendanceStatus.PRESENT, ChouseisanCsvImporter.parseStatusSymbol("出席"))
    }

    // R2-#14. DispatchPlanEditViewModel: applyAutoAssign で selfArrivalPlayerIds も同期される
    @Test
    fun dispatchPlanEditViewModel_applyAutoAssign_syncsSelfArrivalPlayerIds() = kotlinx.coroutines.runBlocking {
        val dir = java.nio.file.Files.createTempDirectory("r2_dispatch_vm_").toFile()
        try {
            val repo = DefaultDataRepository(dir, ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined)
            val existingPlan = DispatchPlan(
                id = 1L,
                teamId = 1L,
                date = "2026-12-23",
                title = "テスト配車",
                assignments = listOf(
                    VehicleAssignment(
                        vehicleId = 1L,
                        vehicleName = "A車",
                        driverName = "運転手",
                        playerIds = listOf(10L)
                    )
                ),
                selfArrivalPlayerIds = listOf(10L, 11L)
            )
            repo.insertDispatchPlan(existingPlan)
            val vm = com.example.baseballscoresheet.ui.dispatch.DispatchPlanEditViewModel(
                repository = repo,
                planId = 1L,
                isCopy = false,
                todayStr = "2026-12-23"
            )
            vm.applyAutoAssign(
                mode = DispatchLogic.AutoAssignMode.GRADE_BALANCED_RANDOM,
                participatingPlayerIds = listOf(10L, 11L),
                playersById = emptyMap(),
                vehiclesById = emptyMap()
            )
            val selfArrivals = vm.uiState.value.selfArrivalPlayerIds
            assertFalse(10L in selfArrivals)
            assertTrue(11L in selfArrivals)
        } finally {
            dir.deleteRecursively()
        }
    }

    // R2-#15. ChouseisanCsvImporter: 非閏年 2/29・4/31 等の無効日付は date="" ＋ 警告出力
    @Test
    fun chouseisanCsvImporter_invalidCalendarDate_warnsWithoutSilentFallback() {
        val players = listOf(Player(1L, 1L, "山田太郎", "", 1, "右投右打"))
        val csv = "日程,山田太郎\n2026/02/28 練習,○\n2026/02/29 練習,○\n2026/04/31 試合,○\n"
        val parsed = ChouseisanCsvImporter.parseCsv(
            bytes = csv.toByteArray(Charsets.UTF_8),
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = emptyList(),
            existingRecords = emptyList(),
            teamId = 1L
        )
        assertEquals("2026-02-28", parsed.events[0].date)
        assertEquals("", parsed.events[1].date)
        assertEquals("", parsed.events[2].date)
        assertTrue(parsed.warnings.any { it.contains("無効な日付を検出しました") && it.contains("02/29") })
        assertTrue(parsed.warnings.any { it.contains("無効な日付を検出しました") && it.contains("04/31") })
    }

    // R2-#16. PracticePdfExporter: 27班目以降が AA班・AB班 となり PlainText / HTML でも共通利用される
    @Test
    fun practicePdfExporter_resolveGroupLabel_handlesOver26Groups() {
        val exporter = com.example.baseballscoresheet.ui.practice.PracticePdfExporter
        assertEquals("A班", exporter.resolveGroupLabel(0))
        assertEquals("Z班", exporter.resolveGroupLabel(25))
        assertEquals("AA班", exporter.resolveGroupLabel(26))
        assertEquals("AB班", exporter.resolveGroupLabel(27))
        assertEquals("カスタム班", exporter.resolveGroupLabel(26, "カスタム班"))
    }
}
