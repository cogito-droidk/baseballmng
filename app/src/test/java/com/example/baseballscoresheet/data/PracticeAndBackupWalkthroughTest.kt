package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.practice.calculatePracticeItemDurationMinutes
import com.example.baseballscoresheet.ui.practice.parseTimeToMinutesOrNull
import com.example.baseballscoresheet.ui.stats.BoardTeam
import com.example.baseballscoresheet.ui.stats.PointRule
import com.example.baseballscoresheet.ui.stats.TournamentBoard
import com.example.baseballscoresheet.ui.stats.TournamentBoardType
import java.nio.charset.StandardCharsets
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 横断シナリオ統合テスト:
 * 1. 練習の前後ウォークスルー（調整さん CSV → 配車計画 → 練習計画・時刻計算 → PracticeAnalyticsCalculator）
 * 2. 全エンティティ入りフルバックアップ往復（および欠損フィールド・未知キー混入時の復元耐性）
 */
class PracticeAndBackupWalkthroughTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun refCalendar(year: Int, month1Based: Int, day: Int): Calendar =
        Calendar.getInstance().apply {
            clear()
            set(year, month1Based - 1, day, 12, 0, 0)
        }

    // --- 1. 練習の前後ウォークスルー ---

    @Test
    fun chouseisanCsv_bomBlankLinesInvalidSymbolsAndSameNameCollision_parsesSafely() {
        val players = listOf(
            Player(1L, 1L, "佐藤 太郎", "さとう たろう", 1, "右投右打", "投手", "6年"),
            Player(2L, 1L, "佐藤 次郎", "さとう じろう", 2, "右投右打", "捕手", "4年")
        )
        val coaches = listOf(
            Coach(10L, 1L, "山田 監督", "監督")
        )
        // UTF-8 BOM + 空行 + 同姓同名衝突リスク（苗字のみ「佐藤」）+ 不正記号
        val csvBody = buildString {
            appendLine("練習出欠テスト")
            appendLine()
            appendLine("日程,佐藤 太郎,佐藤,山田 監督,謎の人")
            appendLine("5/10(土) 午前練習,〇,×,△,???")
            appendLine()
            appendLine("5/11(日) 午後練習,◯,✕,-,")
        }
        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val bytes = bomBytes + csvBody.toByteArray(StandardCharsets.UTF_8)

        val result = ChouseisanCsvImporter.parseCsv(
            bytes = bytes,
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = coaches,
            teamId = 1L
        )
        assertEquals("UTF-8", result.detectedEncoding)
        assertEquals(2, result.events.size)
        assertEquals(4, result.members.size)
        assertEquals(ChouseisanCsvImporter.MemberMapping.PlayerTarget(1L), result.members[0].defaultMapping)
        assertEquals(ChouseisanCsvImporter.MemberMapping.CoachTarget(10L), result.members[2].defaultMapping)
        assertEquals(AttendanceStatus.PRESENT, result.events[0].statusesByColumn[0])
        assertEquals(AttendanceStatus.ABSENT, result.events[0].statusesByColumn[1])
        assertEquals(AttendanceStatus.UNDECIDED, result.events[0].statusesByColumn[3])
    }

    @Test
    fun dispatchAndPracticeWalkthrough_zeroCapacityShortCarsCancelledPlansAndAnalytics() {
        val p1 = Player(1L, 1L, "A", "えー", 1, "右投右打", "投手", "6年")
        val p2 = Player(2L, 1L, "B", "びー", 2, "右投右打", "捕手", "5年")
        val p3 = Player(3L, 1L, "C", "しー", 3, "右投右打", "遊撃", "4年")
        val playersById = listOf(p1, p2, p3).associateBy { it.id }

        // 定員 0 車と定員 1 車の混在 -> 残り枠を超えた選手は unassignedPlayerIds に入る
        val zeroCapCar = TeamVehicle(id = 10L, teamId = 1L, name = "荷物車", normalCapacity = 0)
        val oneCapCar = TeamVehicle(id = 11L, teamId = 1L, name = "軽自動車", normalCapacity = 1)
        val vehiclesById = mapOf(zeroCapCar.id to zeroCapCar, oneCapCar.id to oneCapCar)

        val assigned = DispatchLogic.autoAssignPlayers(
            assignments = listOf(
                VehicleAssignment(vehicleId = zeroCapCar.id, vehicleName = zeroCapCar.name),
                VehicleAssignment(vehicleId = oneCapCar.id, vehicleName = oneCapCar.name)
            ),
            participatingPlayerIds = listOf(p1.id, p2.id, p3.id),
            selfArrivalPlayerIds = emptyList(),
            playersById = playersById,
            vehiclesById = vehiclesById,
            mode = DispatchLogic.AutoAssignMode.GRADE_BALANCED_RANDOM
        )
        assertEquals(0, assigned.assignments[0].playerIds.size)
        assertEquals(1, assigned.assignments[1].playerIds.size)
        assertEquals(2, assigned.unassignedPlayerIds.size)

        // 時刻パースとローテーション時間計算
        assertEquals(540, parseTimeToMinutesOrNull("09:00"))
        assertNull(parseTimeToMinutesOrNull("invalid"))
        val rotItem = PracticeItem(
            id = "rot-1",
            type = PracticeItemType.ROTATION,
            title = "ローテーション",
            category = "攻撃",
            durationMinutes = 15,
            rounds = 3,
            restBetweenRoundsMinutes = 5
        )
        assertEquals(55, calculatePracticeItemDurationMinutes(rotItem))

        // PracticeAnalyticsCalculator: 中止・0分・期間外が混在しても正確に集計
        val activePlan = PracticePlan(
            id = 1L,
            teamId = 1L,
            date = "2026-05-10",
            title = "午前練習",
            items = listOf(
                PracticeItem(id = "i1", title = "キャッチボール", category = "全体", durationMinutes = 20),
                PracticeItem(id = "i2", title = "0分メモ", category = "全体", durationMinutes = 0)
            )
        )
        val cancelledPlan = activePlan.copy(id = 2L, date = "2026-05-11", title = "雨天中止", isCancelled = true)
        val lastYearPlan = activePlan.copy(id = 3L, date = "2024-05-10", title = "旧年度練習")
        val snapshot = PracticeAnalyticsCalculator.calculate(
            plans = listOf(activePlan, cancelledPlan, lastYearPlan),
            period = PracticeAnalyticsPeriod.THIS_FISCAL_YEAR,
            excludeCancelled = true,
            todayCalendar = refCalendar(2026, 6, 1)
        )
        assertEquals(1, snapshot.planCount)
        assertEquals(1, snapshot.cancelledPlanCount)
        assertEquals(20, snapshot.totalMinutes)
    }

    // --- 2. 全エンティティ入りフルバックアップ往復テスト ---

    @Test
    fun fullBackupRoundTrip_allEntitiesPreservedAndToleratesMissingFields() = runBlocking {
        val srcDir = tempFolder.newFolder("full_backup_src")
        val dstDir = tempFolder.newFolder("full_backup_dst")
        val io = Dispatchers.Unconfined

        val srcJson = JsonFileStore(srcDir)
        val srcDispatch = DispatchDataStore(srcJson, io)
        val srcTeam = TeamDataStore(srcJson, srcDispatch, io)
        val srcGame = GameDataStore(srcJson, io)
        val srcPractice = PracticeDataStore(srcJson, InMemoryPracticeMigrationStore(), io)
        val srcAttendance = AttendanceDataStore(srcJson, io)
        val srcUmpire = UmpireDataStore(srcJson, io)
        val srcSettings = SettingsDataStore(srcJson, io)
        val srcTools = PracticeToolsDataStore(srcJson, io)

        var srcBoards = listOf(
            TournamentBoard(
                id = "board-full",
                title = "春季リーグ",
                tournamentName = "春季大会",
                type = TournamentBoardType.LEAGUE,
                pointRule = PointRule.WIN3_DRAW1_LOSS0,
                teams = listOf(
                    BoardTeam("my", "桜ヶ丘", "桜", isMyTeam = true, linkedTeamId = 1L),
                    BoardTeam("opp_2", "東小", "東", isMyTeam = false, linkedTeamId = 2L)
                ),
                updatedAt = 12345L
            )
        )

        // 全エンティティを投入
        srcTeam.insertTeamsBatch(
            listOf(Team(1L, "桜ヶ丘", "桜", isMyTeam = true), Team(2L, "東小", "東"))
        )
        val divId = srcTeam.insertTeamDivision(TeamDivision(0L, 1L, "Aチーム", "A"))
        srcTeam.insertPlayer(Player(10L, 1L, "佐藤", "さとう", 1, "右投右打", "投手", "6年", divisionIds = listOf(divId)))
        srcTeam.insertCoach(Coach(20L, 1L, "山田監督", "監督", label = "6年父"))
        val s2025 = srcTeam.createSeason(1L, "2025年度", 2025, null, false, false, false, false)
        val s2026 = srcTeam.createSeason(1L, "2026年度", 2026, s2025.id, true, false, false, true)
        srcTeam.upsertSeasonPlayer(SeasonPlayer(s2026.id, 10L, 1, "6年", "投手", divisionIds = listOf(divId)))
        srcTeam.upsertSeasonCoach(SeasonCoach(s2026.id, 20L, "監督", "6年父"))

        val vId = srcDispatch.insertVehicle(
            TeamVehicle(0L, 1L, "佐藤車", familyPlayerIds = listOf(10L), divisionIds = listOf(divId)),
            currentSeasonIdForTeam = srcTeam::currentSeasonIdForTeam
        )
        srcDispatch.insertDispatchPlan(
            DispatchPlan(100L, 1L, seasonId = s2026.id, divisionId = divId, date = "2026-05-01", assignments = listOf(VehicleAssignment(vId, "佐藤車", playerIds = listOf(10L)))),
            currentMyTeamSeasonId = srcTeam::currentMyTeamSeasonId
        )

        srcGame.insertGame(Game(200L, "2026-05-01", 1L, 2L, "球場", "", isFinished = true, seasonId = s2026.id), currentMyTeamSeasonId = srcTeam::currentMyTeamSeasonId)
        srcGame.insertGame(
            Game(201L, "2026-05-02", 1L, 2L, "手入力", "", isFinished = true, seasonId = s2026.id, manualStats = ManualGameStats(4, 2, sourceLabel = "manual")),
            currentMyTeamSeasonId = srcTeam::currentMyTeamSeasonId
        )
        srcGame.insertLineupPlan(LineupPlan(300L, 1L, "2026-05-01", "Aプラン", 1000L, seasonId = s2026.id), srcTeam::currentMyTeamSeasonId)

        srcPractice.insertPracticePlan(
            PracticePlan(400L, 1L, "2026-05-03", "午前練習", seasonId = s2026.id, divisionIds = listOf(divId)),
            srcTeam::currentMyTeamSeasonId
        )
        srcPractice.insertDrillNote(DrillNote(500L, 1L, "ゴロ捕球", "守備"))

        srcAttendance.insertAttendanceRecord(
            AttendanceRecord(600L, 1L, seasonId = s2026.id, divisionIds = listOf(divId), date = "2026-05-03", playerStatuses = mapOf(10L to AttendanceStatus.PRESENT)),
            srcTeam::currentMyTeamSeasonId
        )

        val frames = listOf(PoseFrame(100L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.5f, 0.5f, 0.9f))))
        val formRecord = FormCheckRecord(
            id = 700L,
            playerId = 10L,
            mode = FormCheckMode.PITCHING,
            videoUri = "file:///local/form_700.mp4",
            durationMs = 5_000L,
            measuredAt = 1_750_000_000_000L,
            frames = frames,
            diagnosis = FormCheckAnalyzer.analyze(FormCheckMode.PITCHING, frames),
            clipStartMs = 500L,
            clipEndMs = 4_500L,
            peakActionMs = 2_500L
        )
        srcTools.saveFormCheckRecord(formRecord)
        srcSettings.updateThemeMode(ThemeMode.DARK)

        val srcCoordinator = BackupCoordinator(
            teamStore = srcTeam,
            gameStore = srcGame,
            practiceStore = srcPractice,
            attendanceStore = srcAttendance,
            dispatchStore = srcDispatch,
            umpireStore = srcUmpire,
            settingsStore = srcSettings,
            ioDispatcher = io,
            tournamentBoardLoader = { srcBoards },
            tournamentBoardSaver = { srcBoards = it; true },
            practiceToolsStore = srcTools
        )

        val exportedJson = srcCoordinator.exportSelectedData(BackupCategory.entries.toSet())
        // 未知フィールド混入でも安全にデコードできること
        val mutatedJson = exportedJson.replaceFirst("{", "{\"unknownFutureField\":\"ignored\",")
        val decoded = requireNotNull(BackupCodec.decode(mutatedJson))

        val dstJson = JsonFileStore(dstDir)
        val dstDispatch = DispatchDataStore(dstJson, io)
        val dstTeam = TeamDataStore(dstJson, dstDispatch, io)
        val dstGame = GameDataStore(dstJson, io)
        val dstPractice = PracticeDataStore(dstJson, InMemoryPracticeMigrationStore(), io)
        val dstAttendance = AttendanceDataStore(dstJson, io)
        val dstUmpire = UmpireDataStore(dstJson, io)
        val dstSettings = SettingsDataStore(dstJson, io)
        val dstTools = PracticeToolsDataStore(dstJson, io)
        var dstBoards = emptyList<TournamentBoard>()

        val dstCoordinator = BackupCoordinator(
            teamStore = dstTeam,
            gameStore = dstGame,
            practiceStore = dstPractice,
            attendanceStore = dstAttendance,
            dispatchStore = dstDispatch,
            umpireStore = dstUmpire,
            settingsStore = dstSettings,
            ioDispatcher = io,
            tournamentBoardLoader = { dstBoards },
            tournamentBoardSaver = { dstBoards = it; true },
            practiceToolsStore = dstTools
        )

        assertTrue(dstCoordinator.importAllData(decoded))
        assertEquals(2, dstTeam.teams.value.size)
        assertEquals(2, dstTeam.teamSeasons.value.size)
        assertEquals(1, dstTeam.teamDivisions.value.size)
        assertEquals(1, dstTeam.players.value.size)
        assertEquals(1, dstTeam.coaches.value.size)
        assertEquals(2, dstGame.games.value.size)
        assertEquals(1, dstGame.lineupPlans.value.size)
        assertEquals(1, dstPractice.practicePlans.value.size)
        assertEquals(1, dstPractice.drillNotes.value.size)
        assertEquals(1, dstAttendance.attendanceRecords.value.size)
        assertEquals(1, dstDispatch.vehicles.value.size)
        assertEquals(1, dstDispatch.dispatchPlans.value.size)
        assertEquals(1, dstBoards.size)
        assertEquals(listOf(formRecord), dstTools.data.value.formCheckRecords)
        assertEquals(ThemeMode.DARK, dstSettings.appSettings.value.themeMode)
        assertNotNull(dstTeam.seasonPlayers.value.firstOrNull { it.seasonId == s2026.id && it.playerId == 10L })
    }
}
