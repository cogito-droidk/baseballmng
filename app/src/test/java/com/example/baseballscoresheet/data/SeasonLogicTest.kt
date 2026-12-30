package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SeasonLogicTest {

    @Test
    fun fiscalYearCalculation_handlesBoundaryBetweenMarchAndApril() {
        val marchCal = Calendar.getInstance().apply { set(2026, Calendar.MARCH, 31) }
        val aprilCal = Calendar.getInstance().apply { set(2026, Calendar.APRIL, 1) }

        assertEquals(2025, SeasonLogic.currentFiscalYear(marchCal))
        assertEquals(2026, SeasonLogic.currentFiscalYear(aprilCal))
        assertEquals(2025, SeasonLogic.fiscalYearFromDateString("2026-03-15"))
        assertEquals(2026, SeasonLogic.fiscalYearFromDateString("2026-04-01"))
        assertNull(SeasonLogic.fiscalYearFromDateString("invalid"))
    }

    @Test
    fun advanceGrade_advancesProperlyAndGraduatesSixthGrade() {
        assertEquals("1年", SeasonLogic.advanceGrade(Player.GRADE_PRE_ENROLLED))
        assertEquals("2年", SeasonLogic.advanceGrade("1年"))
        assertEquals("4年", SeasonLogic.advanceGrade("3年"))
        assertEquals("6年", SeasonLogic.advanceGrade("5年"))
        assertNull(SeasonLogic.advanceGrade("6年"))
        assertEquals("一般", SeasonLogic.advanceGrade("一般"))
    }

    @Test
    fun coachLabelNormalizationAndAdvancement_removesNoAndAdvancesGrade() {
        assertEquals("4年父", SeasonLogic.normalizeCoachLabel("4年の父"))
        assertEquals("3年母", SeasonLogic.normalizeCoachLabel("３年の母"))
        assertEquals("4年父", SeasonLogic.advanceCoachLabel("3年の父"))
        assertEquals("5年父", SeasonLogic.advanceCoachLabel("4年父"))
        assertEquals("OB", SeasonLogic.advanceCoachLabel("6年父"))
        assertTrue(SeasonLogic.coachMatchesGrade("4年父", "4年"))
        assertTrue(SeasonLogic.coachMatchesGrade("４年の母", "4年"))
        assertFalse(SeasonLogic.coachMatchesGrade("3年父", "4年"))
    }

    @Test
    fun buildCopiedSeasonPlayersAndCoaches_advancesGradesAndDeactivatesGraduates() {
        val sourcePlayers = listOf(
            SeasonPlayer(seasonId = 1L, playerId = 10L, uniformNumber = 1, grade = "6年", isActive = true),
            SeasonPlayer(seasonId = 1L, playerId = 11L, uniformNumber = 2, grade = "3年", isActive = true),
            SeasonPlayer(seasonId = 1L, playerId = 12L, uniformNumber = 3, grade = "4年", isActive = false)
        )
        val copiedKeepNums = SeasonLogic.buildCopiedSeasonPlayers(
            newSeasonId = 2L,
            sourcePlayers = sourcePlayers,
            advanceGrades = true,
            deactivateGraduated = true,
            resetUniformNumbers = false
        )
        assertEquals(2, copiedKeepNums.size) // 非在籍の playerId=12 は既定で除外
        val p10 = copiedKeepNums.first { it.playerId == 10L }
        val p11 = copiedKeepNums.first { it.playerId == 11L }
        assertFalse(p10.isActive)
        assertTrue(p10.excludeFromDefaultPractice)
        assertTrue(p11.isActive)
        assertEquals("4年", p11.grade)
        assertEquals(2, p11.uniformNumber)

        val copiedResetNums = SeasonLogic.buildCopiedSeasonPlayers(
            newSeasonId = 2L,
            sourcePlayers = sourcePlayers,
            advanceGrades = true,
            deactivateGraduated = true,
            resetUniformNumbers = true
        )
        assertEquals(Player.UNIFORM_NUMBER_NONE, copiedResetNums.first { it.playerId == 11L }.uniformNumber)

        val sourceCoaches = listOf(
            SeasonCoach(seasonId = 1L, coachId = 20L, role = "コーチ", label = "6年父", isActive = true),
            SeasonCoach(seasonId = 1L, coachId = 21L, role = "コーチ", label = "3年の父", isActive = true)
        )
        val copiedCoaches = SeasonLogic.buildCopiedSeasonCoaches(
            newSeasonId = 2L,
            sourceCoaches = sourceCoaches,
            advanceGrades = true,
            deactivateGraduated = true
        )
        val c20 = copiedCoaches.first { it.coachId == 20L }
        val c21 = copiedCoaches.first { it.coachId == 21L }
        assertFalse(c20.isActive)
        assertEquals("OB", c20.label)
        assertTrue(c21.isActive)
        assertEquals("4年父", c21.label)
    }

    @Test
    fun resolveLineupUniformNumber_followsSnapshotThenSeasonThenPlayer() {
        val player = Player(id = 1L, teamId = 1L, name = "太郎", kana = "たろう", defaultUniformNumber = 10, throwBat = "右投右打")
        val seasonPlayer = SeasonPlayer(seasonId = 1L, playerId = 1L, uniformNumber = 7)
        val lineupWithSnap = GameLineup(gameId = 100L, playerId = 1L, teamId = 1L, battingOrder = 1, position = "ピッチャー", isStarter = true, uniformNumber = 3)
        val lineupWithoutSnap = lineupWithSnap.copy(uniformNumber = null)

        assertEquals(3, SeasonLogic.resolveLineupUniformNumber(lineupWithSnap, player, seasonPlayer))
        assertEquals(7, SeasonLogic.resolveLineupUniformNumber(lineupWithoutSnap, player, seasonPlayer))
        assertEquals(10, SeasonLogic.resolveLineupUniformNumber(lineupWithoutSnap, player, null))
        assertEquals(3, player.withLineupUniform(lineupWithSnap, seasonPlayer).defaultUniformNumber)
    }

    @Test
    fun backupCodec_roundTripsSeasonDataAndUniformSnapshot() {
        val backup = AppBackupData(
            teamSeasons = listOf(TeamSeason(id = 1L, teamId = 1L, name = "2026年度", fiscalYear = 2026, isCurrent = true)),
            seasonPlayers = listOf(SeasonPlayer(seasonId = 1L, playerId = 10L, uniformNumber = 5, grade = "4年", isActive = true)),
            seasonCoaches = listOf(SeasonCoach(seasonId = 1L, coachId = 20L, role = "コーチ", label = "4年父", isActive = false, excludeFromDefaultPractice = true)),
            lineups = listOf(GameLineup(gameId = 99L, playerId = 10L, teamId = 1L, battingOrder = 1, position = "ショート", isStarter = true, uniformNumber = 5))
        )
        val encoded = BackupCodec.encode(backup)
        val decoded = BackupCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(1, decoded!!.teamSeasons.size)
        assertEquals("2026年度", decoded.teamSeasons.first().name)
        assertEquals(5, decoded.seasonPlayers.first().uniformNumber)
        assertEquals("4年父", decoded.seasonCoaches.first().label)
        assertFalse(decoded.seasonCoaches.first().isActive)
        assertEquals(5, decoded.lineups.first().uniformNumber)
    }

    @Test
    fun divisionFiltering_supportsMultipleAffiliationsAndBackupRoundTrip() {
        val divA = TeamDivision(id = 1L, teamId = 1L, name = "Aチーム", shortName = "A", sortOrder = 1)
        val divB = TeamDivision(id = 2L, teamId = 1L, name = "Bチーム", shortName = "B", sortOrder = 2)
        val divisions = listOf(divA, divB)

        val p1 = Player(id = 1L, teamId = 1L, name = "太郎", kana = "たろう", defaultUniformNumber = 1, throwBat = "右投右打", divisionIds = listOf(1L))
        val p2 = Player(id = 2L, teamId = 1L, name = "次郎", kana = "じろう", defaultUniformNumber = 2, throwBat = "右投右打", divisionIds = listOf(1L, 2L))
        val p3 = Player(id = 3L, teamId = 1L, name = "三郎", kana = "さぶろう", defaultUniformNumber = 3, throwBat = "右投右打", divisionIds = listOf(2L))
        val players = listOf(p1, p2, p3)

        assertEquals(listOf(1L, 2L), SeasonLogic.filterPlayersByDivision(players, 1L).map { it.id })
        assertEquals(listOf(2L, 3L), SeasonLogic.filterPlayersByDivision(players, 2L).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), SeasonLogic.filterPlayersByDivision(players, null).map { it.id })
        assertEquals(listOf("A", "B"), SeasonLogic.resolveDivisionNames(p2.divisionIds, divisions, useShortName = true))

        val sp2 = SeasonPlayer(seasonId = 10L, playerId = 2L, uniformNumber = 12, grade = "4年", divisionIds = listOf(1L, 2L))
        val copied = SeasonLogic.buildCopiedSeasonPlayers(newSeasonId = 11L, sourcePlayers = listOf(sp2))
        assertEquals(listOf(1L, 2L), copied.first().divisionIds)
        assertEquals(listOf(1L, 2L), p1.withSeason(sp2).divisionIds)

        val games = listOf(
            Game(id = 1L, date = "2026-04-10", homeTeamId = 1L, visitorTeamId = 2L, location = "", memo = "", divisionId = 1L),
            Game(id = 2L, date = "2026-04-11", homeTeamId = 1L, visitorTeamId = 2L, location = "", memo = "", divisionId = 2L),
            Game(id = 3L, date = "2026-04-12", homeTeamId = 1L, visitorTeamId = 2L, location = "", memo = "", divisionId = null)
        )
        assertEquals(listOf(1L), SeasonLogic.filterGamesByDivision(games, 1L).map { it.id })
        assertEquals(3, SeasonLogic.filterGamesByDivision(games, null).size)

        val plans = listOf(
            PracticePlan(id = 1L, teamId = 1L, date = "2026-04-10", title = "A練習", divisionIds = listOf(1L)),
            PracticePlan(id = 2L, teamId = 1L, date = "2026-04-11", title = "合同", divisionIds = listOf(1L, 2L)),
            PracticePlan(id = 3L, teamId = 1L, date = "2026-04-12", title = "全体", divisionIds = emptyList())
        )
        assertEquals(listOf(1L, 2L), SeasonLogic.filterPracticePlansByDivision(plans, 1L).map { it.id })
        assertEquals(3, SeasonLogic.filterPracticePlansByDivision(plans, null).size)

        val backup = AppBackupData(
            teamDivisions = divisions,
            seasonPlayers = listOf(sp2),
            games = games,
            practicePlans = plans
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(backup))
        assertNotNull(decoded)
        assertEquals(2, decoded!!.teamDivisions.size)
        assertEquals(listOf(1L, 2L), decoded.seasonPlayers.first().divisionIds)
        assertEquals(1L, decoded.games.first().divisionId)
        assertEquals(listOf(1L, 2L), decoded.practicePlans[1].divisionIds)
    }

    @Test
    fun applyBulkDivisions_supportsAddReplaceAndRemoveModes() {
        // ADD: 既存部門を保持しつつ重複なく追加
        assertEquals(
            listOf(1L, 2L, 3L),
            SeasonLogic.applyBulkDivisions(
                currentDivisionIds = listOf(1L, 2L),
                targetDivisionIds = listOf(2L, 3L, 3L),
                mode = BulkDivisionMode.ADD
            )
        )

        // REPLACE: 指定した部門のみで上書き（重複排除）
        assertEquals(
            listOf(2L, 3L),
            SeasonLogic.applyBulkDivisions(
                currentDivisionIds = listOf(1L, 2L),
                targetDivisionIds = listOf(2L, 3L, 2L),
                mode = BulkDivisionMode.REPLACE
            )
        )

        // REPLACE (空): 全解除
        assertEquals(
            emptyList<Long>(),
            SeasonLogic.applyBulkDivisions(
                currentDivisionIds = listOf(1L, 2L),
                targetDivisionIds = emptyList(),
                mode = BulkDivisionMode.REPLACE
            )
        )

        // REMOVE: 指定した部門だけ外し、存在しないIDは無視
        assertEquals(
            listOf(1L),
            SeasonLogic.applyBulkDivisions(
                currentDivisionIds = listOf(1L, 2L, 3L),
                targetDivisionIds = listOf(2L, 3L, 99L),
                mode = BulkDivisionMode.REMOVE
            )
        )
    }

    @Test
    fun summarizeGradeCounts_sortsGradesAndCountsCorrectly() {
        assertEquals(emptyList<GradeCountItem>(), SeasonLogic.summarizeGradeCounts(emptyList()))

        fun samplePlayer(id: Long, name: String, grade: String) = Player(
            id = id,
            teamId = 1,
            name = name,
            kana = "",
            defaultUniformNumber = Player.UNIFORM_NUMBER_NONE,
            throwBat = "右投右打",
            grade = grade
        )

        val players = listOf(
            samplePlayer(1, "A", "4年"),
            samplePlayer(2, "B", "6年"),
            samplePlayer(3, "C", " 6年 "),
            samplePlayer(4, "D", Player.GRADE_PRE_ENROLLED),
            samplePlayer(5, "E", ""),
            samplePlayer(6, "F", "1年"),
            samplePlayer(7, "G", "一般")
        )

        val summary = SeasonLogic.summarizeGradeCounts(players)
        assertEquals(
            listOf("6年" to 2, "4年" to 1, "1年" to 1, "未入団" to 1, "一般" to 1, "未設定" to 1),
            summary.map { it.label to it.count }
        )
        assertEquals("", summary.last().gradeKey)
    }

    @Test
    fun filterPlayersByGrade_filtersByNormalizedKey() {
        fun samplePlayer(id: Long, name: String, grade: String) = Player(
            id = id,
            teamId = 1,
            name = name,
            kana = "",
            defaultUniformNumber = Player.UNIFORM_NUMBER_NONE,
            throwBat = "右投右打",
            grade = grade
        )

        val players = listOf(
            samplePlayer(1, "A", "6年"),
            samplePlayer(2, "B", " 6年 "),
            samplePlayer(3, "C", "5年"),
            samplePlayer(4, "D", "")
        )

        assertEquals(4, SeasonLogic.filterPlayersByGrade(players, null).size)
        assertEquals(listOf(1L, 2L), SeasonLogic.filterPlayersByGrade(players, "6年").map { it.id })
        assertEquals(listOf(4L), SeasonLogic.filterPlayersByGrade(players, "").map { it.id })
    }

    @Test
    fun multiGradeCoachLabel_advancesAllGradesAndOnlyGraduatesWhenOnlySixthGrade() {
        assertEquals("5年父", SeasonLogic.advanceCoachLabel("6年・4年父"))
        assertEquals("5年父", SeasonLogic.advanceCoachLabel("4年・6年父"))
        assertEquals("6年・3年母", SeasonLogic.advanceCoachLabel("5年・2年母"))
        assertEquals("1年父", SeasonLogic.advanceCoachLabel("6年・未入団父"))
        assertEquals("4年・3年・2年父", SeasonLogic.advanceCoachLabel("3年・2年・1年父"))
        assertEquals("OB", SeasonLogic.advanceCoachLabel("6年父"))

        assertFalse(SeasonLogic.isGraduatingCoachLabel("6年・4年父"))
        assertFalse(SeasonLogic.isGraduatingCoachLabel("6年・未入団父"))
        assertTrue(SeasonLogic.isGraduatingCoachLabel("6年父"))
        assertTrue(SeasonLogic.isGraduatingCoachLabel("６年の母"))
    }

    @Test
    fun seasonPeriodHelpers_handleBoundsFallbackAndValidation() {
        // 両方あり（年跨ぎ含む）
        val both = TeamSeason(
            id = 1L,
            teamId = 1L,
            name = "2026年度",
            fiscalYear = 2026,
            startYearMonth = "2026-04",
            endYearMonth = "2027-03"
        )
        assertEquals("2026/04〜2027/03", SeasonLogic.formatPeriodLabel(both))
        assertEquals("2026-04-01" to "2027-03-31", SeasonLogic.resolveDateBounds(both))
        assertTrue(SeasonLogic.matchesDate(both, "2026-04-01"))
        assertTrue(SeasonLogic.matchesDate(both, "2027-01-15"))
        assertTrue(SeasonLogic.matchesDate(both, "2027-03-31"))
        assertFalse(SeasonLogic.matchesDate(both, "2026-03-31"))
        assertFalse(SeasonLogic.matchesDate(both, "2027-04-01"))

        // 開始のみ
        val startOnly = TeamSeason(
            id = 2L,
            teamId = 1L,
            name = "2026年秋〜",
            fiscalYear = 2026,
            startYearMonth = "2026-09",
            endYearMonth = null
        )
        assertEquals("2026/09〜", SeasonLogic.formatPeriodLabel(startOnly))
        assertEquals("2026-09-01" to null, SeasonLogic.resolveDateBounds(startOnly))
        assertFalse(SeasonLogic.matchesDate(startOnly, "2026-08-31"))
        assertTrue(SeasonLogic.matchesDate(startOnly, "2026-09-01"))
        assertTrue(SeasonLogic.matchesDate(startOnly, "2028-01-01"))

        // 終了のみ
        val endOnly = TeamSeason(
            id = 3L,
            teamId = 1L,
            name = "〜2027年2月",
            fiscalYear = 2026,
            startYearMonth = null,
            endYearMonth = "2027-02"
        )
        assertEquals("〜2027/02", SeasonLogic.formatPeriodLabel(endOnly))
        assertEquals(null to "2027-02-28", SeasonLogic.resolveDateBounds(endOnly))
        assertTrue(SeasonLogic.matchesDate(endOnly, "2025-01-01"))
        assertTrue(SeasonLogic.matchesDate(endOnly, "2027-02-28"))
        assertFalse(SeasonLogic.matchesDate(endOnly, "2027-03-01"))

        // 両方 null（従来の fiscalYear 4月〜翌3月へフォールバック）
        val fallback = TeamSeason(
            id = 4L,
            teamId = 1L,
            name = "2026年度",
            fiscalYear = 2026,
            startYearMonth = null,
            endYearMonth = null
        )
        assertNull(SeasonLogic.formatPeriodLabel(fallback))
        assertEquals("2026-04-01" to "2027-03-31", SeasonLogic.resolveDateBounds(fallback))
        assertTrue(SeasonLogic.matchesDate(fallback, "2026-04-01"))
        assertTrue(SeasonLogic.matchesDate(fallback, "2027-03-31"))
        assertFalse(SeasonLogic.matchesDate(fallback, "2026-03-31"))
        assertFalse(SeasonLogic.matchesDate(fallback, "2027-04-01"))

        // バリデーション（正常・不正形式・不正順序）
        assertNull(SeasonLogic.validateSeasonPeriod(null, null))
        assertNull(SeasonLogic.validateSeasonPeriod("2026-04", "2027-03"))
        assertNull(SeasonLogic.validateSeasonPeriod("2026-09", null))
        assertNull(SeasonLogic.validateSeasonPeriod(null, "2027-02"))
        assertNotNull(SeasonLogic.validateSeasonPeriod("2026-13", "2027-03"))
        assertNotNull(SeasonLogic.validateSeasonPeriod("2026-04", "invalid"))
        assertNotNull(SeasonLogic.validateSeasonPeriod("2027-04", "2027-03"))
    }

    @Test
    fun dateNormalizationAndBounds_handleEndMonthAndSlashDatesSafely() {
        assertEquals("2026-12-20", SeasonLogic.normalizeDateOrNull("2026-12-20"))
        assertEquals("2026-12-20", SeasonLogic.normalizeDateOrNull("2026/12/20"))
        assertEquals("2026-04-05", SeasonLogic.normalizeDateOrNull("2026/4/5"))
        assertNull(SeasonLogic.normalizeDateOrNull("2026-12"))
        assertNull(SeasonLogic.normalizeDateOrNull(""))

        val season = TeamSeason(
            id = 10L,
            teamId = 1L,
            name = "2026年シーズン",
            fiscalYear = 2026,
            startYearMonth = "2026-01",
            endYearMonth = "2026-12"
        )
        assertTrue(SeasonLogic.hasExplicitPeriod(season))
        val (startDate, endDate) = SeasonLogic.resolveExplicitDateBounds(season)
        assertEquals("2026-01-01", startDate)
        assertEquals("2026-12-31", endDate)

        // 終了月の日付（"2026-12-20" / "2026/12/20"）が確実にヒットする
        assertTrue(SeasonLogic.isDateInBounds("2026-12-20", startDate, endDate))
        assertTrue(SeasonLogic.isDateInBounds("2026/12/20", startDate, endDate))
        // YYYY-MM 境界が直接渡されても安全に月末正規化される
        assertTrue(SeasonLogic.isDateInBounds("2026-12-20", "2026-01", "2026-12"))
        assertFalse(SeasonLogic.isDateInBounds("2025-12-31", startDate, endDate))
        assertFalse(SeasonLogic.isDateInBounds("2027-01-01", startDate, endDate))

        val noPeriodSeason = TeamSeason(
            id = 11L,
            teamId = 1L,
            name = "期間未設定",
            fiscalYear = 2026,
            startYearMonth = null,
            endYearMonth = null
        )
        assertFalse(SeasonLogic.hasExplicitPeriod(noPeriodSeason))
        assertEquals(null to null, SeasonLogic.resolveExplicitDateBounds(noPeriodSeason))
    }

    @Test
    fun normalizeDateOrNull_rejectsInvalidCalendarDates() {
        assertEquals("2024-02-29", SeasonLogic.normalizeDateOrNull("2024-02-29"))
        assertNull(SeasonLogic.normalizeDateOrNull("2026-02-29"))
        assertNull(SeasonLogic.normalizeDateOrNull("2026-09-31"))
        assertNull(SeasonLogic.normalizeDateOrNull("2026-04-31"))
    }

    @Test
    fun advanceCoachLabel_removesSixthGradeRoleTokenForSiblingCoaches() {
        assertEquals("4年父", SeasonLogic.advanceCoachLabel("6年父・3年父"))
        assertEquals("4年父", SeasonLogic.advanceCoachLabel("3年父・6年父"))
        assertEquals("5年母", SeasonLogic.advanceCoachLabel("6年母/4年母"))
        assertEquals("OB", SeasonLogic.advanceCoachLabel("6年父"))
        assertEquals("6年父", SeasonLogic.advanceCoachLabel("5年父・6年父"))
    }

    @Test
    fun resolveMemberForSeason_matchesSeasonNullAndUnregisteredRules() {
        val player = Player(1L, 1L, "選手", "", 1, "右投右打", isActive = true)
        val sp = SeasonPlayer(seasonId = 10L, playerId = 1L, uniformNumber = 10, isActive = true)
        assertTrue(SeasonLogic.resolvePlayerForSeason(player, seasonId = null, seasonPlayer = null).isActive)
        assertFalse(SeasonLogic.resolvePlayerForSeason(player, seasonId = 10L, seasonPlayer = null).isActive)
        assertTrue(SeasonLogic.resolvePlayerForSeason(player, seasonId = 10L, seasonPlayer = sp).isActive)

        val coach = Coach(10L, 1L, "指導者", "コーチ", isActive = true)
        val sc = SeasonCoach(seasonId = 10L, coachId = 10L, isActive = true)
        assertTrue(SeasonLogic.resolveCoachForSeason(coach, seasonId = null, seasonCoach = null).isActive)
        assertFalse(SeasonLogic.resolveCoachForSeason(coach, seasonId = 10L, seasonCoach = null).isActive)
        assertTrue(SeasonLogic.resolveCoachForSeason(coach, seasonId = 10L, seasonCoach = sc).isActive)
    }

    @Test
    fun deleteSeason_lastRemainingSeason_preservesSeasonReferencesAndSeasonVehicles() =
        kotlinx.coroutines.runBlocking {
            val dir = java.nio.file.Files.createTempDirectory("delete_last_season").toFile()
            try {
                val repo = DefaultDataRepository(
                    baseDir = dir,
                    migrationStore = InMemoryPracticeMigrationStore(version = 4)
                )
                repo.awaitInitialized()
                val myTeam = repo.teams.value.first { it.isMyTeam }
                val onlySeason = repo.teamSeasons.value.first { it.teamId == myTeam.id }
                val oppTeam = Team(id = 200L, name = "相手", abbreviation = "相", isMyTeam = false)
                repo.insertTeam(oppTeam)
                val game = Game(
                    id = 300L,
                    date = "2026-05-01",
                    homeTeamId = myTeam.id,
                    visitorTeamId = oppTeam.id,
                    location = "",
                    memo = "",
                    seasonId = onlySeason.id
                )
                repo.insertGame(game)
                val vehicle = TeamVehicle(id = 1L, teamId = myTeam.id, name = "テスト号", normalCapacity = 5)
                repo.insertVehicle(vehicle)
                val beforeVehicles = repo.seasonVehicles.value.filter { it.seasonId == onlySeason.id }
                assertTrue(beforeVehicles.isNotEmpty())

                // 最後の1年度を削除しようとしてもスキップされ、関連参照が壊れないこと
                repo.deleteSeason(onlySeason.id)

                assertTrue(repo.teamSeasons.value.any { it.id == onlySeason.id })
                assertEquals(onlySeason.id, repo.games.value.first { it.id == game.id }.seasonId)
                assertEquals(beforeVehicles, repo.seasonVehicles.value.filter { it.seasonId == onlySeason.id })
            } finally {
                dir.deleteRecursively()
            }
        }
}
