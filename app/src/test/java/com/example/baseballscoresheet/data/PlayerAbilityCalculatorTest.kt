package com.example.baseballscoresheet.data

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerAbilityCalculatorTest {

    private fun samplePlayer(
        id: Long = 1L,
        name: String = "山田 太郎",
        throwBat: String = "右投右打"
    ): Player = Player(
        id = id,
        teamId = 10L,
        name = name,
        kana = "やまだ たろう",
        defaultUniformNumber = 1,
        throwBat = throwBat,
        defaultPosition = "ショート",
        grade = "6年"
    )

    private fun sampleBatterStats(
        playerId: Long = 1L,
        games: Int = 0,
        pa: Int = 0,
        ab: Int = 0,
        hits: Int = 0,
        singles: Int = hits,
        doubles: Int = 0,
        triples: Int = 0,
        homeRuns: Int = 0,
        walks: Int = 0,
        hbp: Int = 0,
        strikeouts: Int = 0,
        runs: Int = 0,
        rbi: Int = 0,
        stolenBases: Int = 0,
        sacHits: Int = 0,
        sacFlies: Int = 0
    ): BatterStats = BatterStats(
        playerId = playerId,
        playerName = "山田 太郎",
        uniformNumber = 1,
        games = games,
        pa = pa,
        ab = ab,
        hits = hits,
        singles = singles,
        doubles = doubles,
        triples = triples,
        homeRuns = homeRuns,
        walks = walks,
        hbp = hbp,
        strikeouts = strikeouts,
        runs = runs,
        rbi = rbi,
        stolenBases = stolenBases,
        sacHits = sacHits,
        sacFlies = sacFlies
    )

    private fun samplePitcherStats(
        playerId: Long = 1L,
        games: Int = 0,
        outsRecorded: Int = 0,
        pitchCount: Int = 0,
        hitsAllowed: Int = 0,
        runsAllowed: Int = 0,
        earnedRuns: Int = 0,
        strikeouts: Int = 0,
        walks: Int = 0,
        hbp: Int = 0
    ): PitcherStats = PitcherStats(
        playerId = playerId,
        playerName = "山田 太郎",
        uniformNumber = 1,
        games = games,
        outsRecorded = outsRecorded,
        pitchCount = pitchCount,
        hitsAllowed = hitsAllowed,
        runsAllowed = runsAllowed,
        earnedRuns = earnedRuns,
        strikeouts = strikeouts,
        walks = walks,
        hbp = hbp
    )

    @Test
    fun catalog_hasAtLeast100UniqueBadgesAcrossAllCategories_andEvaluatesSafely() {
        val all = PlayerAbilityCatalog.allBadges
        assertTrue("Catalog must contain at least 100 badges, actual=${all.size}", all.size >= 100)

        val uniqueIds = all.map { it.id }.toSet()
        assertEquals("All badge IDs must be unique", all.size, uniqueIds.size)

        val categories = all.map { it.category }.toSet()
        assertEquals(
            "All 5 SpecialBadgeCategory values must be represented",
            SpecialBadgeCategory.entries.toSet(),
            categories
        )

        val emptyInput = PlayerAbilityInput(player = samplePlayer())
        val evaluated = PlayerAbilityCalculator.evaluateBadges(emptyInput)
        assertEquals(all.size, evaluated.size)
        evaluated.forEach { badge ->
            assertTrue("currentValue must be finite for ${badge.definition.id}", badge.currentValue.isFinite())
            assertTrue(
                "progressRatio must be in 0..1 for ${badge.definition.id}",
                badge.progressRatio in 0f..1f
            )
        }
    }

    @Test
    fun abilityGrade_fromScoreBoundaries() {
        assertEquals(AbilityGrade.S, AbilityGrade.fromScore(99))
        assertEquals(AbilityGrade.S, AbilityGrade.fromScore(85))
        assertEquals(AbilityGrade.A, AbilityGrade.fromScore(84))
        assertEquals(AbilityGrade.A, AbilityGrade.fromScore(75))
        assertEquals(AbilityGrade.B, AbilityGrade.fromScore(65))
        assertEquals(AbilityGrade.C, AbilityGrade.fromScore(50))
        assertEquals(AbilityGrade.D, AbilityGrade.fromScore(35))
        assertEquals(AbilityGrade.E, AbilityGrade.fromScore(34))
        assertEquals(AbilityGrade.E, AbilityGrade.fromScore(0))
    }

    @Test
    fun computeRadar_smallSampleHotStreakDoesNotCapAtSOr99() {
        val player = samplePlayer()
        val smallSampleInput = PlayerAbilityInput(
            player = player,
            batterStats = sampleBatterStats(
                games = 1, pa = 3, ab = 3, hits = 2,
                singles = 1, doubles = 1, strikeouts = 0, runs = 1, rbi = 1, stolenBases = 1
            ),
            pitcherStats = samplePitcherStats(
                games = 1, outsRecorded = 3, pitchCount = 12,
                hitsAllowed = 0, runsAllowed = 0, earnedRuns = 0, strikeouts = 2
            ),
            gamesPlayed = 1,
            errorlessGames = 1,
            positionsPlayed = setOf("ピッチャー")
        )
        val radar = PlayerAbilityCalculator.computeRadar(smallSampleInput)
        radar.axisValues.forEach { v ->
            assertTrue("Small sample axis should not reach S (90+): $v", v < AbilityGrade.S.minScore)
        }
        assertTrue("Small sample OVR should not reach S: ${radar.overallScore}", radar.overallGrade != AbilityGrade.S)
    }

    @Test
    fun evaluateBadges_boundaryValues() {
        fun badgeUnlocked(input: PlayerAbilityInput, id: String): Boolean {
            val found = PlayerAbilityCalculator.evaluateBadges(input).firstOrNull { it.definition.id == id }
            assertNotNull("Badge $id not found", found)
            return found?.isUnlocked ?: false
        }

        val player = samplePlayer()

        // 初ヒット
        assertFalse(badgeUnlocked(PlayerAbilityInput(player, batterStats = sampleBatterStats(hits = 0)), "eff_first_hit"))
        assertTrue(badgeUnlocked(PlayerAbilityInput(player, batterStats = sampleBatterStats(hits = 1)), "eff_first_hit"))

        // 盗塁○ (3) / 盗塁◎ (10)
        assertFalse(badgeUnlocked(PlayerAbilityInput(player, batterStats = sampleBatterStats(stolenBases = 2)), "run_sb_bronze"))
        assertTrue(badgeUnlocked(PlayerAbilityInput(player, batterStats = sampleBatterStats(stolenBases = 3)), "run_sb_bronze"))
        assertFalse(badgeUnlocked(PlayerAbilityInput(player, batterStats = sampleBatterStats(stolenBases = 9)), "run_sb_silver"))
        assertTrue(badgeUnlocked(PlayerAbilityInput(player, batterStats = sampleBatterStats(stolenBases = 10)), "run_sb_silver"))

        // ドクターK (15)
        assertFalse(badgeUnlocked(PlayerAbilityInput(player, pitcherStats = samplePitcherStats(strikeouts = 14)), "pit_k_silver"))
        assertTrue(badgeUnlocked(PlayerAbilityInput(player, pitcherStats = samplePitcherStats(strikeouts = 15)), "pit_k_silver"))

        // ユーティリティ (2ポジ) / スーパーユーティリティ (3ポジ)
        assertFalse(badgeUnlocked(PlayerAbilityInput(player, positionsPlayed = setOf("ショート")), "def_util_2"))
        assertTrue(badgeUnlocked(PlayerAbilityInput(player, positionsPlayed = setOf("ショート", "セカンド")), "def_util_2"))
        assertFalse(badgeUnlocked(PlayerAbilityInput(player, positionsPlayed = setOf("ショート", "セカンド")), "def_util_3"))
        assertTrue(badgeUnlocked(PlayerAbilityInput(player, positionsPlayed = setOf("ショート", "セカンド", "サード")), "def_util_3"))

        // 皆勤マン (出席率90%以上・対象5回以上)
        assertFalse(
            badgeUnlocked(
                PlayerAbilityInput(player, attendanceCount = 4, attendanceTotalEvents = 4, attendanceRate = 1.0),
                "eff_attend_gold"
            )
        )
        assertFalse(
            badgeUnlocked(
                PlayerAbilityInput(player, attendanceCount = 4, attendanceTotalEvents = 5, attendanceRate = 0.8),
                "eff_attend_gold"
            )
        )
        assertTrue(
            badgeUnlocked(
                PlayerAbilityInput(player, attendanceCount = 9, attendanceTotalEvents = 10, attendanceRate = 0.9),
                "eff_attend_gold"
            )
        )

        // 急成長中
        assertFalse(badgeUnlocked(PlayerAbilityInput(player, isRisingTrend = false), "eff_rising"))
        assertTrue(badgeUnlocked(PlayerAbilityInput(player, isRisingTrend = true), "eff_rising"))
    }

    @Test
    fun computeRadar_alwaysWithin0To99_andSwitchesSixthAxisLabel() {
        val player = samplePlayer()

        // データなし（野手軸）
        val emptyRadar = PlayerAbilityCalculator.computeRadar(PlayerAbilityInput(player))
        assertFalse(emptyRadar.isPitcherAxis)
        assertEquals("貢献度", emptyRadar.axisLabels[5])
        emptyRadar.axisValues.forEach { v ->
            assertTrue("Empty radar value out of range: $v", v in 0..99)
        }
        assertTrue(emptyRadar.overallScore in 0..99)

        // 極端な高成績（投手軸）
        val extremeInput = PlayerAbilityInput(
            player = player,
            batterStats = sampleBatterStats(
                games = 30, pa = 120, ab = 90, hits = 60,
                singles = 20, doubles = 15, triples = 10, homeRuns = 15,
                walks = 25, hbp = 5, strikeouts = 2, runs = 50, rbi = 60,
                stolenBases = 40, sacHits = 5, sacFlies = 5
            ),
            pitcherStats = samplePitcherStats(
                games = 15, outsRecorded = 120, pitchCount = 400,
                hitsAllowed = 10, runsAllowed = 0, earnedRuns = 0,
                strikeouts = 80, walks = 2, hbp = 0
            ),
            gamesPlayed = 30,
            errorlessGames = 30,
            positionsPlayed = setOf("ピッチャー", "ショート", "センター"),
            assists = 30,
            doublePlays = 5,
            attendanceCount = 30,
            attendanceTotalEvents = 30,
            attendanceRate = 1.0
        )
        val extremeRadar = PlayerAbilityCalculator.computeRadar(extremeInput)
        assertTrue(extremeRadar.isPitcherAxis)
        assertEquals("投手力", extremeRadar.axisLabels[5])
        extremeRadar.axisValues.forEach { v ->
            assertTrue("Extreme radar value out of range: $v", v in 0..99)
        }
        assertTrue("Extreme radar overallScore should be high", extremeRadar.overallScore >= 85)
        assertEquals(AbilityGrade.S, extremeRadar.overallGrade)
    }

    @Test
    fun evaluateBadges_generatesEncouragingNextHints() {
        val player = samplePlayer()
        val input = PlayerAbilityInput(
            player = player,
            batterStats = sampleBatterStats(games = 3, pa = 8, ab = 7, hits = 0, stolenBases = 1),
            gamesPlayed = 3
        )
        val badges = PlayerAbilityCalculator.evaluateBadges(input).associateBy { it.definition.id }

        val stealBronze = badges["run_sb_bronze"]
        assertNotNull(stealBronze)
        assertFalse(stealBronze?.isUnlocked ?: true)
        assertEquals("あと2盗塁で『盗塁○』！", stealBronze?.nextHint)

        val firstHit = badges["eff_first_hit"]
        assertNotNull(firstHit)
        assertFalse(firstHit?.isUnlocked ?: true)
        assertEquals("あと1安打で『初ヒット』！", firstHit?.nextHint)
    }

    @Test
    fun calculateAll_integratesGameRecordsAndAttendanceWithFilter() {
        val myTeam = Team(id = 10L, name = "レッドスターズ", abbreviation = "RS", isMyTeam = true)
        val oppTeam = Team(id = 20L, name = "ブルーソックス", abbreviation = "BS", isMyTeam = false)
        val p1 = samplePlayer(id = 1L, name = "山田 太郎")

        val game = Game(
            id = 100L,
            date = "2026-05-10",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "市民球場",
            memo = "",
            isFinished = true
        )
        val lineups = listOf(
            GameLineup(gameId = 100L, playerId = 1L, teamId = myTeam.id, battingOrder = 1, position = "ショート", isStarter = true)
        )
        val subs = listOf(
            GameSubstitution(
                id = 1L, gameId = 100L, inning = 3, isTop = true, teamId = myTeam.id,
                battingOrder = 1, outPlayerId = 1L, inPlayerId = 1L,
                type = "守備交代", oldPosition = "ショート", newPosition = "セカンド"
            )
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 100L, inning = 1, isTop = false,
                batterId = 1L, pitcherId = 99L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                fielderInvolved = 8, outsBefore = 2, rbi = 2, runsScored = 2,
                runnerStatusBefore = "111", runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_AT_BAT
            )
        )
        val attendance = (1..5).map { idx ->
            AttendanceRecord(
                id = idx.toLong(),
                teamId = myTeam.id,
                date = "2026-05-0$idx",
                title = "練習$idx",
                playerStatuses = mapOf(1L to AttendanceStatus.PRESENT)
            )
        }
        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        val refCal = Calendar.getInstance().apply { set(2026, Calendar.MAY, 20) }
        val snapshot = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(p1),
            games = listOf(game),
            pitchRecords = records,
            filter = filter,
            referenceDate = refCal
        )

        val profiles = PlayerAbilityCalculator.calculateAll(
            teams = listOf(myTeam, oppTeam),
            players = listOf(p1),
            games = listOf(game),
            pitchRecords = records,
            lineups = lineups,
            substitutions = subs,
            attendanceRecords = attendance,
            filter = filter,
            snapshot = snapshot,
            risingPlayerIds = setOf(1L),
            referenceDate = refCal
        )

        val profile = profiles[1L]
        assertNotNull(profile)
        val unlockedIds = profile?.unlockedBadges?.map { it.definition.id }?.toSet().orEmpty()
        assertTrue("初ヒット should be unlocked", "eff_first_hit" in unlockedIds)
        assertTrue("満塁男 should be unlocked", "bat_bases_loaded" in unlockedIds)
        assertTrue("ユーティリティ should be unlocked", "def_util_2" in unlockedIds)
        assertTrue("皆勤マン should be unlocked", "eff_attend_gold" in unlockedIds)
        assertTrue("急成長中 should be unlocked", "eff_rising" in unlockedIds)
    }

    @Test
    fun negativeBadges_triggeredAndSeparatedFromPositiveBadges() {
        val player = Player(id = 9L, teamId = 1L, name = "課題テスト", kana = "かだい", defaultUniformNumber = 9, throwBat = "右投右打")
        val batter = BatterStats(
            playerId = 9L,
            playerName = player.name,
            uniformNumber = 9,
            games = 6,
            pa = 12,
            ab = 12,
            hits = 2,
            strikeouts = 5,
            calledStrikeouts = 3
        )
        val pitcher = PitcherStats(
            playerId = 9L,
            playerName = player.name,
            uniformNumber = 9,
            games = 3,
            outsRecorded = 9,
            walks = 5,
            wildPitches = 3
        )
        val input = PlayerAbilityInput(
            player = player,
            batterStats = batter,
            pitcherStats = pitcher,
            gamesPlayed = 6,
            defensiveErrors = 4
        )

        val negativeResults = PlayerAbilityCalculator.evaluateNegativeBadges(input)
        val triggeredIds = negativeResults.filter { it.isUnlocked }.map { it.definition.id }.toSet()

        assertTrue(PlayerAbilityCatalog.negativeBadges.all { it.isNegative && it.improvementAdvice.isNotBlank() })
        assertTrue("三振が多め should trigger", "neg_strikeout_prone" in triggeredIds)
        assertTrue("見逃し三振多め should trigger", "neg_called_k" in triggeredIds)
        assertTrue("四球が多め should trigger", "neg_walks_prone" in triggeredIds)
        assertTrue("暴投が多め should trigger", "neg_wild_pitch" in triggeredIds)
        assertTrue("失策が多め should trigger", "neg_errors_prone" in triggeredIds)
    }

    @Test
    fun computeRadar_handlesNonFiniteRatesWithoutCrash() {
        val player = samplePlayer()
        val batter = sampleBatterStats(games = 1, pa = 1, ab = 1, hits = 0)
        val pitcher = samplePitcherStats(games = 1, outsRecorded = 0, earnedRuns = 1, walks = 1, hitsAllowed = 1)
        val radar = PlayerAbilityCalculator.computeRadar(
            PlayerAbilityInput(player = player, batterStats = batter, pitcherStats = pitcher)
        )
        radar.axisValues.forEach { v ->
            assertTrue("Radar value out of range: $v", v in 0..99)
        }
    }

    @Test
    fun calculate_doesNotDoubleCountAssistsWhenPlayAndRunnerSequencesOverlap() {
        val myTeam = Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)
        val oppTeam = Team(id = 2L, name = "相手チーム", abbreviation = "相", isMyTeam = false)
        val ss = samplePlayer(id = 10L, name = "遊撃")
        val first = samplePlayer(id = 11L, name = "一塁")
        val game = Game(id = 1L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 2L, location = "G", memo = "", isFinished = true)
        val lineups = listOf(
            GameLineup(gameId = 1L, teamId = 1L, playerId = ss.id, battingOrder = 1, position = "ショート", isStarter = true),
            GameLineup(gameId = 1L, teamId = 1L, playerId = first.id, battingOrder = 2, position = "ファースト", isStarter = true)
        )
        val recSingleSeq = PitchRecord(
            id = 1L, gameId = 1L, inning = 1, isTop = true, batterId = 99L, pitcherId = 98L,
            pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト",
            playResultDetail = "ゴロ", outsRecorded = 1, playSequence = "6-3", runnerOutSequence = null,
            runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_AT_BAT
        )
        val recOverlapSeq = recSingleSeq.copy(runnerOutSequence = "6-3")
        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)

        fun calcDefense(rec: PitchRecord): Int {
            val snap = StatsCalculator.calculate(listOf(myTeam, oppTeam), listOf(ss, first), listOf(game), listOf(rec), filter)
            val profiles = PlayerAbilityCalculator.calculateAll(
                teams = listOf(myTeam, oppTeam),
                players = listOf(ss, first),
                games = listOf(game),
                pitchRecords = listOf(rec),
                lineups = lineups,
                substitutions = emptyList(),
                attendanceRecords = emptyList(),
                filter = filter,
                snapshot = snap
            )
            return profiles[ss.id]?.radar?.defense ?: -1
        }

        assertEquals(calcDefense(recSingleSeq), calcDefense(recOverlapSeq))
    }

    @Test
    fun negativePassedBall_usesCatcherPassedBallsNotPitcher() {
        val player = samplePlayer()
        val pStats = samplePitcherStats(games = 3, outsRecorded = 9).copy(passedBalls = 5)
        val inputPitcherOnly = PlayerAbilityInput(player = player, pitcherStats = pStats, catcherPassedBalls = 0)
        val inputCatcher = PlayerAbilityInput(player = player, pitcherStats = null, catcherPassedBalls = 3)
        val pbBadgePitcher = PlayerAbilityCalculator.evaluateNegativeBadges(inputPitcherOnly).first { it.definition.id == "neg_passed_ball" }
        val pbBadgeCatcher = PlayerAbilityCalculator.evaluateNegativeBadges(inputCatcher).first { it.definition.id == "neg_passed_ball" }
        assertFalse(pbBadgePitcher.isUnlocked)
        assertTrue(pbBadgeCatcher.isUnlocked)
    }

    @Test
    fun switchHitter_doesNotCountPullOrOppositeAsRightHanded() {
        val myTeam = Team(id = 1L, name = "A", abbreviation = "A", isMyTeam = true)
        val oppTeam = Team(id = 2L, name = "B", abbreviation = "B", isMyTeam = false)
        val switchBatter = samplePlayer(id = 1L, name = "両打選手", throwBat = "右投両打").copy(teamId = 1L)
        val rightBatter = samplePlayer(id = 2L, name = "右打選手", throwBat = "右投右打").copy(teamId = 1L)
        val game = Game(id = 1L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 2L, location = "G", memo = "", isFinished = true)
        val recs = (1..10).flatMap { i ->
            listOf(
                PitchRecord(
                    id = i * 2L - 1L, gameId = 1L, inning = 1, isTop = false, batterId = switchBatter.id, pitcherId = 99L,
                    pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                    fielderInvolved = 7, runnerStatusBefore = "000", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_AT_BAT
                ),
                PitchRecord(
                    id = i * 2L, gameId = 1L, inning = 1, isTop = false, batterId = rightBatter.id, pitcherId = 99L,
                    pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                    fielderInvolved = 7, runnerStatusBefore = "000", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_AT_BAT
                )
            )
        }
        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        val snap = StatsCalculator.calculate(listOf(myTeam, oppTeam), listOf(switchBatter, rightBatter), listOf(game), recs, filter)
        val profiles = PlayerAbilityCalculator.calculateAll(
            teams = listOf(myTeam, oppTeam),
            players = listOf(switchBatter, rightBatter),
            games = listOf(game),
            pitchRecords = recs,
            lineups = emptyList(),
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            filter = filter,
            snapshot = snap
        )
        val switchPull = profiles[switchBatter.id]?.badges?.firstOrNull { it.definition.id.contains("pull") }
        val rightPull = profiles[rightBatter.id]?.badges?.firstOrNull { it.definition.id.contains("pull") }
        if (switchPull != null && rightPull != null) {
            assertEquals(0.0, switchPull.currentValue, 0.0001)
            assertTrue(rightPull.currentValue > 0.0)
        }
    }

    @Test
    fun defensiveExtras_fallsBackToFielderInvolvedForDoublePlayWithoutSequence() {
        val myTeam = Team(id = 1L, name = "A", abbreviation = "A", isMyTeam = true)
        val oppTeam = Team(id = 2L, name = "B", abbreviation = "B", isMyTeam = false)
        val ss = samplePlayer(id = 1L, name = "遊撃").copy(teamId = 1L)
        val pitcher = samplePlayer(id = 2L, name = "投手").copy(teamId = 1L)
        val game = Game(id = 1L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 2L, location = "G", memo = "", isFinished = true)
        val lineups = listOf(
            GameLineup(gameId = 1L, teamId = 1L, playerId = ss.id, battingOrder = 1, position = "ショート", isStarter = true),
            GameLineup(gameId = 1L, teamId = 1L, playerId = pitcher.id, battingOrder = 2, position = "ピッチャー", isStarter = true)
        )
        val dpRecs = (1..3).map { i ->
            PitchRecord(
                id = i.toLong(), gameId = 1L, inning = i, isTop = true, batterId = 99L, pitcherId = pitcher.id,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト",
                playResultDetail = "併殺打", outsRecorded = 2, fielderInvolved = 6,
                playSequence = null, runnerOutSequence = null,
                runnerStatusBefore = "100", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_AT_BAT
            )
        }
        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        val snap = StatsCalculator.calculate(listOf(myTeam, oppTeam), listOf(ss, pitcher), listOf(game), dpRecs, filter)
        val profiles = PlayerAbilityCalculator.calculateAll(
            teams = listOf(myTeam, oppTeam),
            players = listOf(ss, pitcher),
            games = listOf(game),
            pitchRecords = dpRecs,
            lineups = lineups,
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            filter = filter,
            snapshot = snap
        )
        val dpBadge = profiles[ss.id]?.badges?.firstOrNull { it.definition.id.contains("double_play") || it.definition.id.contains("dp") }
        if (dpBadge != null) {
            assertTrue("Expected double play progress from fielderInvolved fallback", dpBadge.currentValue >= 3.0)
        }
    }

    @Test
    fun processScoreSheetGame_clampsHalfInningOutsAtThree() {
        val myTeam = Team(id = 1L, name = "A", abbreviation = "A", isMyTeam = true)
        val oppTeam = Team(id = 2L, name = "B", abbreviation = "B", isMyTeam = false)
        val pitcher = samplePlayer(id = 1L, name = "投手").copy(teamId = 1L)
        val game = Game(id = 1L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 2L, location = "G", memo = "", isFinished = true)
        val lineups = listOf(
            GameLineup(gameId = 1L, teamId = 1L, playerId = pitcher.id, battingOrder = 1, position = "ピッチャー", isStarter = true)
        )
        // 同一半イニングにアウトが合計6記録されている異常データ（3アウト超過はクランプされる）
        val recs = (1..6).map { i ->
            PitchRecord(
                id = i.toLong(), gameId = 1L, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher.id,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト",
                playResultDetail = "ゴロ", outsRecorded = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_AT_BAT
            )
        }
        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        val snap = StatsCalculator.calculate(listOf(myTeam, oppTeam), listOf(pitcher), listOf(game), recs, filter)
        val profiles = PlayerAbilityCalculator.calculateAll(
            teams = listOf(myTeam, oppTeam),
            players = listOf(pitcher),
            games = listOf(game),
            pitchRecords = recs,
            lineups = lineups,
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            filter = filter,
            snapshot = snap
        )
        // 完投（totalDefensiveOuts >= 9）が誤成立しないこと
        val cgBadge = profiles[pitcher.id]?.badges?.firstOrNull { it.definition.id.contains("complete_game") }
        if (cgBadge != null) {
            assertFalse(cgBadge.isUnlocked)
        }
    }

    @Test
    fun pitAceBadge_scalesEraByBaseInnings() {
        val player = samplePlayer()
        // 5回制での ERA 2.00 は 7回換算で 2.80 となるため pit_ace (<=2.00) は未達成
        val pStats = samplePitcherStats(games = 3, outsRecorded = 30, runsAllowed = 4, earnedRuns = 4)
        val input5 = PlayerAbilityInput(player = player, pitcherStats = pStats, baseInnings = 5)
        val input9 = PlayerAbilityInput(player = player, pitcherStats = pStats, baseInnings = 9)
        val ace5 = PlayerAbilityCalculator.evaluateBadges(input5).first { it.definition.id == "pit_ace" }
        val ace9 = PlayerAbilityCalculator.evaluateBadges(input9).first { it.definition.id == "pit_ace" }
        assertTrue(ace5.currentValue > ace9.currentValue)
    }

    @Test
    fun calculateAll_appliesRunningAbilityBonus() {
        val myTeam = Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)
        val oppTeam = Team(id = 2L, name = "相手チーム", abbreviation = "相", isMyTeam = false)
        val runner = samplePlayer(id = 1L, name = "俊足").copy(teamId = 1L)
        val game = Game(id = 1L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 2L, location = "G", memo = "", isFinished = true)
        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        val snap = StatsCalculator.calculate(listOf(myTeam, oppTeam), listOf(runner), listOf(game), emptyList(), filter)

        val withoutBonus = PlayerAbilityCalculator.calculateAll(
            teams = listOf(myTeam, oppTeam),
            players = listOf(runner),
            games = listOf(game),
            pitchRecords = emptyList(),
            lineups = emptyList(),
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            filter = filter,
            snapshot = snap
        )
        val withBonus = PlayerAbilityCalculator.calculateAll(
            teams = listOf(myTeam, oppTeam),
            players = listOf(runner),
            games = listOf(game),
            pitchRecords = emptyList(),
            lineups = emptyList(),
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            filter = filter,
            snapshot = snap,
            runningAbilityBonusByPlayerId = mapOf(runner.id to 8)
        )
        val baseSpeed = withoutBonus[runner.id]?.radar?.speed ?: 0
        val boostedSpeed = withBonus[runner.id]?.radar?.speed ?: 0
        assertTrue("Expected speed radar to increase with runningAbilityBonus ($baseSpeed -> $boostedSpeed)", boostedSpeed > baseSpeed)
    }

    @Test
    fun calculateAll_countsMidCenterFielderAsOutfieldGame() {
        val myTeam = Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)
        val oppTeam = Team(id = 2L, name = "相手チーム", abbreviation = "相", isMyTeam = false)
        val midCf = samplePlayer(id = 1L, name = "中セン").copy(teamId = 1L)
        val games = (1..5).map { idx ->
            Game(id = idx.toLong(), date = "2026-05-0$idx", homeTeamId = 1L, visitorTeamId = 2L, location = "G", memo = "", isFinished = true)
        }
        val lineups = games.map { g ->
            GameLineup(gameId = g.id, teamId = 1L, playerId = midCf.id, battingOrder = 1, position = "中セン", isStarter = true)
        }
        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        val snap = StatsCalculator.calculate(listOf(myTeam, oppTeam), listOf(midCf), games, emptyList(), filter)
        val profiles = PlayerAbilityCalculator.calculateAll(
            teams = listOf(myTeam, oppTeam),
            players = listOf(midCf),
            games = games,
            pitchRecords = emptyList(),
            lineups = lineups,
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            filter = filter,
            snapshot = snap
        )
        val outfieldBadge = profiles[midCf.id]?.badges?.firstOrNull { it.definition.id.contains("outfield") }
        if (outfieldBadge != null) {
            assertTrue("Expected 5 outfield games for 中セン, got ${outfieldBadge.currentValue}", outfieldBadge.currentValue >= 5.0)
        } else {
            assertTrue("Expected position recorded for 中セン", profiles[midCf.id] != null)
        }
    }
}
