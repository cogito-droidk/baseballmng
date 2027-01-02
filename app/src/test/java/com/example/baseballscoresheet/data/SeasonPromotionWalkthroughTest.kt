package com.example.baseballscoresheet.data

import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 横断シナリオ統合テスト:
 * 1. 初回起動（全データ 0 件・自チーム未設定）でゼロ除算やクラッシュが起きないこと
 * 2. 進級・年度切替（学年進級・卒団・背番号変更・新入団・選手削除）前後で旧年度記録や関連画面ロジックが壊れないこと
 * 3. マイチーム切替・部門・各削除カスケード後に他チーム混入や孤児参照で壊れないこと
 */
class SeasonPromotionWalkthroughTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun refCalendar(year: Int, month1Based: Int, day: Int): Calendar =
        Calendar.getInstance().apply {
            clear()
            set(year, month1Based - 1, day, 12, 0, 0)
        }

    // --- 1. 初回起動（全データ 0 件・自チーム未設定） ---

    @Test
    fun zeroData_noMyTeam_allAggregatorsReturnSafeEmptyResultsWithoutCrash() {
        val filter = StatsFilterConfig()
        val ref = refCalendar(2026, 5, 1)

        val stats = StatsCalculator.calculate(
            teams = emptyList(),
            players = emptyList(),
            games = emptyList(),
            pitchRecords = emptyList(),
            filter = filter,
            referenceDate = ref,
            currentSeason = null
        )
        assertNull(stats.myTeam)
        assertEquals(0, stats.record.games)
        assertNull(stats.teamBatting.avg)
        assertNull(stats.teamBatting.obp)
        assertNull(stats.teamBatting.slg)
        assertNull(stats.teamPitching.era)
        assertNull(stats.teamPitching.whip)

        val growth = TeamGrowthQuestCalculator.calculate(
            teams = emptyList(),
            players = emptyList(),
            games = emptyList(),
            pitchRecords = emptyList(),
            filter = filter,
            snapshot = stats,
            referenceDate = ref,
            currentSeason = null
        )
        assertEquals(0, growth.currentPower.overallScore)
        assertTrue(growth.growthTimeline.isEmpty())
        assertTrue(growth.milestones.isEmpty())
        assertTrue(growth.quests.isNotEmpty())

        val practice = PracticeAnalyticsCalculator.calculate(
            plans = emptyList(),
            period = PracticeAnalyticsPeriod.THIS_FISCAL_YEAR,
            todayCalendar = ref,
            currentSeason = null
        )
        assertEquals(0, practice.planCount)
        assertEquals(0, practice.totalMinutes)
        assertTrue(practice.categoryDistributions.isEmpty())
        assertTrue(practice.menuStats.isEmpty())

        val attendanceOverview = AttendanceStatsLogic.buildOverview(
            records = emptyList(),
            players = emptyList(),
            coaches = emptyList(),
            seasonPlayers = emptyList(),
            seasonCoaches = emptyList(),
            fallbackSeasonId = null
        )
        assertEquals(0, attendanceOverview.eventCount)
        assertNull(attendanceOverview.playerAverageRate)
        assertNull(attendanceOverview.coachAverageRate)
        assertTrue(
            AttendanceStatsLogic.buildEventTrend(
                emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null
            ).isEmpty()
        )
        assertTrue(
            AttendanceStatsLogic.buildMonthlyTrend(
                emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null
            ).isEmpty()
        )

        val vehicles = DispatchLogic.resolveEligibleVehicles(
            vehicles = emptyList(),
            seasonVehicles = emptyList(),
            teamId = 1L,
            seasonId = null,
            divisionId = null
        )
        assertTrue(vehicles.isEmpty())

        val assign = DispatchLogic.autoAssignPlayers(
            assignments = emptyList(),
            participatingPlayerIds = emptyList(),
            selfArrivalPlayerIds = emptyList(),
            playersById = emptyMap(),
            vehiclesById = emptyMap(),
            mode = DispatchLogic.AutoAssignMode.GRADE_BALANCED_RANDOM
        )
        assertTrue(assign.assignments.isEmpty())
        assertTrue(assign.unassignedPlayerIds.isEmpty())

        assertNull(SeasonLogic.resolveCurrentSeason(emptyList(), null))
        assertTrue(SeasonLogic.summarizeGradeCounts(emptyList()).isEmpty())
    }

    // --- 2. 進級・年度切替の前後 ---

    @Test
    fun seasonPromotion_preservesPastUniformsHandlesGraduationNewJoinerAndDeletedPlayer() = runBlocking {
        val dir = tempFolder.newFolder("season_promotion")
        val io = Dispatchers.Unconfined
        val jsonStore = JsonFileStore(dir)
        val dispatchStore = DispatchDataStore(jsonStore, io)
        val teamStore = TeamDataStore(jsonStore, dispatchStore, io)
        val gameStore = GameDataStore(jsonStore, io)
        val attendanceStore = AttendanceDataStore(jsonStore, io)

        val teamA = Team(1L, "桜ヶ丘A", "桜A", isMyTeam = true)
        val teamOpp = Team(2L, "相手チーム", "相", isMyTeam = false)
        teamStore.insertTeamsBatch(listOf(teamA, teamOpp))

        val p6 = Player(101L, 1L, "卒団太郎", "そつだん", 1, "右投右打", "ピッチャー", "6年")
        val p5 = Player(102L, 1L, "進級次郎", "しんきゅう", 2, "右投左打", "キャッチャー", "5年")
        val p4 = Player(103L, 1L, "退団三郎", "たいだん", 3, "右投右打", "ショート", "4年")
        val p3 = Player(104L, 1L, "弟四郎", "おとうと", 4, "左投左打", "レフト", "3年")
        teamStore.insertPlayersBatch(listOf(p6, p5, p4, p3))

        val coach6Parent = Coach(201L, 1L, "卒団父", "コーチ", label = "6年父")
        val coach5Parent = Coach(202L, 1L, "進級父", "コーチ", label = "5年父")
        teamStore.insertCoach(coach6Parent)
        teamStore.insertCoach(coach5Parent)

        val s2025 = teamStore.createSeason(
            teamId = 1L,
            name = "2025年度",
            fiscalYear = 2025,
            copyFromSeasonId = null,
            advanceGrades = false,
            deactivateGraduated = false,
            resetUniformNumbers = false,
            setAsCurrent = true
        )
        listOf(p6, p5, p4, p3).forEach { p ->
            teamStore.upsertSeasonPlayer(
                SeasonPlayer(s2025.id, p.id, p.defaultUniformNumber, p.grade, p.defaultPosition, isActive = true)
            )
        }
        teamStore.upsertSeasonCoach(SeasonCoach(s2025.id, coach6Parent.id, coach6Parent.role, coach6Parent.label, true))
        teamStore.upsertSeasonCoach(SeasonCoach(s2025.id, coach5Parent.id, coach5Parent.role, coach5Parent.label, true))

        val graduatedOnlyCarId = dispatchStore.insertVehicle(
            TeamVehicle(id = 301L, teamId = 1L, name = "卒団車", familyPlayerIds = listOf(p6.id)),
            currentSeasonIdForTeam = teamStore::currentSeasonIdForTeam
        )
        val siblingCarId = dispatchStore.insertVehicle(
            TeamVehicle(id = 302L, teamId = 1L, name = "兄弟車", familyPlayerIds = listOf(p6.id, p3.id)),
            currentSeasonIdForTeam = teamStore::currentSeasonIdForTeam
        )

        // 2025年度試合と背番号スナップショット
        val game2025 = Game(
            id = 401L,
            date = "2025-09-10",
            homeTeamId = 1L,
            visitorTeamId = 2L,
            location = "市民球場",
            memo = "",
            isFinished = true,
            seasonId = s2025.id
        )
        gameStore.insertGame(game2025, currentMyTeamSeasonId = teamStore::currentMyTeamSeasonId)
        val lineup2025 = GameLineup(
            gameId = game2025.id,
            playerId = p5.id,
            teamId = 1L,
            battingOrder = 1,
            position = "キャッチャー",
            isStarter = true,
            uniformNumber = 2
        )
        gameStore.insertLineups(
            lineups = listOf(lineup2025),
            players = { teamStore.players.value },
            seasonPlayers = { teamStore.seasonPlayers.value }
        )
        gameStore.insertPitchRecord(
            PitchRecord(
                id = 501L,
                gameId = game2025.id,
                inning = 1,
                isTop = false,
                batterId = p5.id,
                pitcherId = 999L,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "単打",
                runnerStatusBefore = "000",
                runnerStatusAfter = "100",
                runsScored = 1
            )
        )

        // 2026年度へ進級コピー
        val s2026 = teamStore.createSeason(
            teamId = 1L,
            name = "2026年度",
            fiscalYear = 2026,
            copyFromSeasonId = s2025.id,
            advanceGrades = true,
            deactivateGraduated = true,
            resetUniformNumbers = false,
            setAsCurrent = true
        )

        val sp2026Map = SeasonLogic.mapByPlayerId(teamStore.seasonPlayers.value.filter { it.seasonId == s2026.id })
        assertFalse(sp2026Map[p6.id]!!.isActive)
        assertEquals("6年", sp2026Map[p5.id]?.grade)
        assertEquals("5年", sp2026Map[p4.id]?.grade)
        assertEquals("4年", sp2026Map[p3.id]?.grade)

        val sc2026Map = teamStore.seasonCoaches.value.filter { it.seasonId == s2026.id }.associateBy { it.coachId }
        assertEquals("OB", sc2026Map[coach6Parent.id]?.label)
        assertFalse(sc2026Map[coach6Parent.id]!!.isActive)
        assertEquals("6年父", sc2026Map[coach5Parent.id]?.label)
        assertTrue(sc2026Map[coach5Parent.id]!!.isActive)

        val eligibleVehicles2026 = DispatchLogic.resolveEligibleVehicles(
            vehicles = dispatchStore.vehicles.value,
            seasonVehicles = dispatchStore.seasonVehicles.value,
            teamId = 1L,
            seasonId = s2026.id
        ).map { it.id }
        assertFalse(graduatedOnlyCarId in eligibleVehicles2026)
        assertTrue(siblingCarId in eligibleVehicles2026)

        // 背番号変更（2026年度は #2 -> #10）、旧年度試合スナップショットは #2 を維持
        teamStore.upsertSeasonPlayer(sp2026Map.getValue(p5.id).copy(uniformNumber = 10))
        val masterP5 = teamStore.players.value.first { it.id == p5.id }
        assertEquals(10, masterP5.defaultUniformNumber)
        assertEquals(2, SeasonLogic.resolveLineupUniformNumber(lineup2025, masterP5, sp2026Map[p5.id]))

        // 新入団選手を追加（2026年度のみアクティブ）
        val pNew = Player(105L, 1L, "新入団五郎", "しんにゅうだん", 15, "右投右打", "セカンド", "1年")
        teamStore.insertPlayer(pNew)
        teamStore.upsertSeasonPlayer(SeasonPlayer(s2026.id, pNew.id, 15, "1年", "セカンド", isActive = true))

        val eligible2025Ids = AttendanceLogic.resolveEligiblePlayers(
            players = teamStore.players.value,
            seasonPlayers = teamStore.seasonPlayers.value,
            teamId = 1L,
            seasonId = s2025.id
        ).map { it.id }.toSet()
        val eligible2026Ids = AttendanceLogic.resolveEligiblePlayers(
            players = teamStore.players.value,
            seasonPlayers = teamStore.seasonPlayers.value,
            teamId = 1L,
            seasonId = s2026.id
        ).map { it.id }.toSet()
        assertTrue(p6.id in eligible2025Ids)
        assertFalse(pNew.id in eligible2025Ids)
        assertFalse(p6.id in eligible2026Ids)
        assertTrue(pNew.id in eligible2026Ids)

        // 配車プランに退団選手を入れてから選手削除 -> 孤児参照が消えること
        dispatchStore.insertDispatchPlan(
            DispatchPlan(
                id = 601L,
                teamId = 1L,
                seasonId = s2026.id,
                date = "2026-04-12",
                assignments = listOf(VehicleAssignment(vehicleId = siblingCarId, playerIds = listOf(p4.id, p3.id))),
                selfArrivalPlayerIds = listOf(p4.id)
            ),
            currentMyTeamSeasonId = teamStore::currentMyTeamSeasonId
        )
        teamStore.deletePlayer(p4.id)

        assertTrue(teamStore.players.value.none { it.id == p4.id })
        assertTrue(teamStore.seasonPlayers.value.none { it.playerId == p4.id })
        val planAfterDelete = dispatchStore.dispatchPlans.value.single()
        assertEquals(listOf(p3.id), planAfterDelete.assignments.single().playerIds)
        assertTrue(planAfterDelete.selfArrivalPlayerIds.isEmpty())

        // 削除済み選手IDが残る出欠レコードの集計でもクラッシュしないこと
        val oldAttendance = AttendanceRecord(
            id = 701L,
            teamId = 1L,
            seasonId = s2025.id,
            date = "2025-10-01",
            playerStatuses = mapOf(p4.id to AttendanceStatus.PRESENT, p5.id to AttendanceStatus.ABSENT)
        )
        attendanceStore.insertAttendanceRecord(oldAttendance, teamStore::currentMyTeamSeasonId)
        val overview = AttendanceStatsLogic.buildOverview(
            records = attendanceStore.attendanceRecords.value,
            players = teamStore.players.value,
            coaches = teamStore.coaches.value,
            seasonPlayers = teamStore.seasonPlayers.value,
            seasonCoaches = teamStore.seasonCoaches.value,
            fallbackSeasonId = s2026.id
        )
        assertEquals(1, overview.eventCount)
        assertNotNull(overview.playerAverageRate)

        // 旧年度試合の打撃成績も全期間集計で壊れないこと
        val allStats = StatsCalculator.calculate(
            teams = teamStore.teams.value,
            players = teamStore.players.value,
            games = gameStore.games.value,
            pitchRecords = gameStore.pitchRecords.value,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL),
            currentSeason = s2026
        )
        val p5Stat = allStats.batters.firstOrNull { it.playerId == p5.id }
        assertNotNull(p5Stat)
        assertEquals(1, p5Stat?.hits)
    }

    // --- 3. マイチーム切替・部門・削除カスケード ---

    @Test
    fun switchMyTeamAndDeleteCascades_isolateTeamsAndClearOrphanReferences() = runBlocking {
        val dir = tempFolder.newFolder("delete_cascades")
        val repo = DefaultDataRepository(baseDir = dir, ioDispatcher = Dispatchers.Unconfined)

        val teamA = Team(1L, "チームA", "A", isMyTeam = true)
        val teamB = Team(2L, "チームB", "B", isMyTeam = false)
        repo.insertTeam(teamA)
        repo.insertTeam(teamB)

        val divAId = repo.insertTeamDivision(TeamDivision(id = 0L, teamId = 1L, name = "A部門", shortName = "A"))
        val pA = Player(10L, 1L, "A選手", "えー", 1, "右投右打", "投手", "6年", divisionIds = listOf(divAId))
        val pB = Player(20L, 2L, "B選手", "びー", 2, "右投右打", "捕手", "5年")
        repo.insertPlayer(pA)
        repo.insertPlayer(pB)

        val sA1 = repo.createSeason(1L, "2025年度", 2025, null, false, false, false, true)
        val sA2 = repo.createSeason(1L, "2026年度", 2026, sA1.id, true, false, false, true)
        val sB1 = repo.createSeason(2L, "2026年度", 2026, null, false, false, false, true)
        repo.upsertSeasonPlayer(SeasonPlayer(sA1.id, pA.id, 1, "6年", "投手", divisionIds = listOf(divAId)))
        repo.upsertSeasonPlayer(SeasonPlayer(sA2.id, pA.id, 1, "6年", "投手", divisionIds = listOf(divAId)))

        val vAId = repo.insertVehicle(
            TeamVehicle(id = 0L, teamId = 1L, name = "A車", familyPlayerIds = listOf(pA.id), divisionIds = listOf(divAId))
        )
        val vBId = repo.insertVehicle(
            TeamVehicle(id = 0L, teamId = 2L, name = "B車", familyPlayerIds = listOf(pB.id))
        )

        repo.insertGame(
            Game(100L, "2025-05-01", 1L, 99L, "球場", "", isFinished = true, seasonId = sA1.id, divisionId = divAId)
        )
        repo.insertLineupPlan(
            LineupPlan(200L, 1L, "2025-05-01", "Aプラン", 1000L, seasonId = sA1.id, divisionId = divAId)
        )
        repo.insertPracticePlan(
            PracticePlan(300L, 1L, "2025-05-02", "A練習", seasonId = sA1.id, divisionIds = listOf(divAId))
        )
        repo.insertAttendanceRecord(
            AttendanceRecord(400L, 1L, seasonId = sA1.id, divisionIds = listOf(divAId), date = "2025-05-02")
        )
        repo.insertDispatchPlan(
            DispatchPlan(
                id = 500L,
                teamId = 1L,
                seasonId = sA1.id,
                divisionId = divAId,
                date = "2025-05-02",
                assignments = listOf(VehicleAssignment(vehicleId = vAId, vehicleName = "A車", playerIds = listOf(pA.id)))
            )
        )
        repo.insertLineupPlan(LineupPlan(201L, 2L, "2026-05-01", "Bプラン", 2000L, seasonId = sB1.id))
        repo.insertPracticePlan(PracticePlan(301L, 2L, "2026-05-02", "B練習", seasonId = sB1.id))
        repo.insertAttendanceRecord(AttendanceRecord(401L, 2L, seasonId = sB1.id, date = "2026-05-02"))
        repo.insertDispatchPlan(
            DispatchPlan(600L, 2L, seasonId = sB1.id, date = "2026-05-02", assignments = listOf(VehicleAssignment(vBId)))
        )

        // マイチーム切替後はチームB基準になり、チームAの試合が混入しない
        repo.setMyTeam(teamB.id)
        val statsForB = StatsCalculator.calculate(
            teams = repo.teams.value,
            players = repo.players.value,
            games = repo.games.value,
            pitchRecords = repo.pitchRecords.value,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        assertEquals(teamB.id, statsForB.myTeam?.id)
        assertEquals(0, statsForB.record.games)

        // 部門削除カスケード
        repo.deleteTeamDivision(divAId)
        assertTrue(repo.teamDivisions.value.none { it.id == divAId })
        assertTrue(repo.players.value.first { it.id == pA.id }.divisionIds.isEmpty())
        assertTrue(repo.seasonPlayers.value.all { divAId !in it.divisionIds })
        assertNull(repo.games.value.first { it.id == 100L }.divisionId)
        assertNull(repo.lineupPlans.value.first { it.id == 200L }.divisionId)
        assertTrue(repo.practicePlans.value.first { it.id == 300L }.divisionIds.isEmpty())
        assertTrue(repo.attendanceRecords.value.first { it.id == 400L }.divisionIds.isEmpty())
        assertNull(repo.dispatchPlans.value.first { it.id == 500L }.divisionId)

        // 車両削除カスケード（割当は臨時車 vehicleId = null にフォールバック）
        repo.deleteVehicle(vAId)
        assertTrue(repo.vehicles.value.none { it.id == vAId })
        assertTrue(repo.seasonVehicles.value.none { it.vehicleId == vAId })
        assertNull(repo.dispatchPlans.value.first { it.id == 500L }.assignments.single().vehicleId)

        // 年度削除カスケード（複数年度あるうち sA1 は削除成功し、参照が null になる）
        repo.deleteSeason(sA1.id)
        assertTrue(repo.teamSeasons.value.none { it.id == sA1.id })
        assertNull(repo.games.value.first { it.id == 100L }.seasonId)
        assertNull(repo.lineupPlans.value.first { it.id == 200L }.seasonId)
        assertNull(repo.practicePlans.value.first { it.id == 300L }.seasonId)
        assertNull(repo.attendanceRecords.value.first { it.id == 400L }.seasonId)
        assertNull(repo.dispatchPlans.value.first { it.id == 500L }.seasonId)
        // DefaultDataRepository が自動生成した初期年度があれば削除し、最後の1年度は削除拒否されること
        val extraSeasons = repo.teamSeasons.value.filter { it.teamId == teamA.id && it.id != sA2.id }
        extraSeasons.forEach { repo.deleteSeason(it.id) }
        assertEquals(1, repo.teamSeasons.value.count { it.teamId == teamA.id })
        repo.deleteSeason(sA2.id)
        assertTrue(repo.teamSeasons.value.any { it.id == sA2.id })

        // マイチーム（チームB）削除 -> チームAへ自動フォールバックし、チームBの関連データのみ削除
        repo.deleteTeam(teamB.id)
        assertEquals(teamA.id, repo.teams.value.firstOrNull { it.isMyTeam }?.id)
        assertTrue(repo.players.value.none { it.teamId == teamB.id })
        assertTrue(repo.vehicles.value.none { it.teamId == teamB.id })
        assertTrue(repo.lineupPlans.value.none { it.teamId == teamB.id })
        assertTrue(repo.practicePlans.value.none { it.teamId == teamB.id })
        assertTrue(repo.attendanceRecords.value.none { it.teamId == teamB.id })
        assertTrue(repo.dispatchPlans.value.none { it.teamId == teamB.id })
        // チームAデータは維持
        assertTrue(repo.players.value.any { it.id == pA.id })
        assertTrue(repo.games.value.any { it.id == 100L })
    }
}
