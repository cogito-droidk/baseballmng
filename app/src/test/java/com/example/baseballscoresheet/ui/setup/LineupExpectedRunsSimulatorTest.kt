package com.example.baseballscoresheet.ui.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineupExpectedRunsSimulatorTest {

    private fun buildUniformLineup(preset: BatterProfilePreset, size: Int = 9): List<BatterRunProfile> {
        return (1..size).map { idx ->
            LineupExpectedRunsSimulator.presetProfile(
                playerId = idx.toLong(),
                playerName = "選手$idx",
                plateAppearances = 20,
                preset = preset
            )
        }
    }

    @Test
    fun fixedSeed_producesDeterministicResult() {
        val lineup = buildUniformLineup(BatterProfilePreset.BALANCED)
        val first = LineupExpectedRunsSimulator.simulate(
            battingOrder = lineup,
            innings = 6,
            simulations = 3000,
            seed = 42L
        )
        val second = LineupExpectedRunsSimulator.simulate(
            battingOrder = lineup,
            innings = 6,
            simulations = 3000,
            seed = 42L
        )
        assertEquals(first.averageRuns, second.averageRuns, 0.0)
        assertEquals(first.distribution, second.distribution)
    }

    @Test
    fun strongLineup_scoresMoreThanWeakLineup() {
        val strong = buildUniformLineup(BatterProfilePreset.POWER)
        val weak = (1..9).map { idx ->
            BatterRunProfile(
                playerId = idx.toLong(),
                playerName = "選手$idx",
                plateAppearances = 20,
                singleRate = 0.12,
                doubleRate = 0.01,
                tripleRate = 0.0,
                homeRunRate = 0.0,
                walkRate = 0.05,
                stealRate = 0.0,
                source = BatterProfileSource.PLAYER_STATS
            )
        }
        val strongRes = LineupExpectedRunsSimulator.simulate(strong, innings = 6, simulations = 3000, seed = 42L)
        val weakRes = LineupExpectedRunsSimulator.simulate(weak, innings = 6, simulations = 3000, seed = 42L)

        assertTrue("強打順(${strongRes.averageRuns}) > 弱打順(${weakRes.averageRuns})", strongRes.averageRuns > weakRes.averageRuns)
        assertTrue(strongRes.distribution.sixPlus > weakRes.distribution.sixPlus)
    }

    @Test
    fun zeroPaPlayer_fallsBackToTeamAverageOrPreset() {
        val countsMap = mapOf(
            1L to RawBatterCounts(playerId = 1L, pa = 10, singles = 3, doubles = 1, walksAndHbp = 2),
            2L to RawBatterCounts(playerId = 2L, pa = 0)
        )
        val teamAvg = LineupExpectedRunsSimulator.buildTeamAverageProfile(countsMap)
        val resolvedAuto = LineupExpectedRunsSimulator.resolveBatterProfile(
            playerId = 2L,
            playerName = "新人",
            counts = countsMap[2L],
            teamAverage = teamAvg,
            presetOverride = null
        )
        assertEquals(BatterProfileSource.TEAM_AVERAGE, resolvedAuto.source)
        assertEquals(teamAvg.singleRate, resolvedAuto.singleRate, 1e-9)

        val resolvedPreset = LineupExpectedRunsSimulator.resolveBatterProfile(
            playerId = 2L,
            playerName = "新人",
            counts = countsMap[2L],
            teamAverage = teamAvg,
            presetOverride = BatterProfilePreset.SPEED
        )
        assertEquals(BatterProfileSource.PRESET, resolvedPreset.source)
        assertEquals(BatterProfilePreset.SPEED, resolvedPreset.preset)
        assertEquals(BatterProfilePreset.SPEED.stealRate, resolvedPreset.stealRate, 1e-9)
    }

    @Test
    fun distribution_sumsToOneAndCompletesUnderOneSecond() {
        val lineup = buildUniformLineup(BatterProfilePreset.BALANCED)
        val res = LineupExpectedRunsSimulator.simulate(
            battingOrder = lineup,
            innings = 6,
            simulations = 5000,
            seed = 42L
        )
        val sum = res.distribution.zero +
            res.distribution.oneToTwo +
            res.distribution.threeToFive +
            res.distribution.sixPlus
        assertEquals(1.0, sum, 1e-9)
        assertTrue("5,000試合試算は1秒以内であること（実際: ${res.elapsedMillis}ms）", res.elapsedMillis < 1000L)
    }

    @Test
    fun formatters_useLocaleUs() {
        assertEquals("4.25", LineupExpectedRunsSimulator.formatRuns(4.25))
        assertEquals("4.3", LineupExpectedRunsSimulator.formatRunsShort(4.26))
        assertEquals("+0.40点", LineupExpectedRunsSimulator.formatDiff(0.4))
        assertEquals("-0.30点", LineupExpectedRunsSimulator.formatDiff(-0.3))
        assertEquals("25%", LineupExpectedRunsSimulator.formatPercent(0.25))
    }

    @Test
    fun threePaThreshold_usesPlayerStatsAtThreePaAndDefaultsToFiveInnings() {
        assertEquals(5, LineupExpectedRunsSimulator.DEFAULT_INNINGS)
        assertEquals(3, LineupExpectedRunsSimulator.MIN_PA_FOR_PLAYER_PROFILE)
        val countsMap = mapOf(
            1L to RawBatterCounts(playerId = 1L, pa = 3, singles = 2),
            2L to RawBatterCounts(playerId = 2L, pa = 2, singles = 2)
        )
        val teamAvg = LineupExpectedRunsSimulator.buildTeamAverageProfile(countsMap)
        val threePa = LineupExpectedRunsSimulator.resolveBatterProfile(1L, "3打席", countsMap[1L], teamAvg)
        val twoPa = LineupExpectedRunsSimulator.resolveBatterProfile(2L, "2打席", countsMap[2L], teamAvg)
        assertEquals(BatterProfileSource.PLAYER_STATS, threePa.source)
        assertEquals(BatterProfileSource.TEAM_AVERAGE, twoPa.source)
    }

    @Test
    fun findBestLineups_returnsSortedDistinctTopThreeOrders() {
        val mix = listOf(
            LineupExpectedRunsSimulator.presetProfile(1L, "A", 10, BatterProfilePreset.SPEED),
            LineupExpectedRunsSimulator.presetProfile(2L, "B", 10, BatterProfilePreset.BALANCED),
            LineupExpectedRunsSimulator.presetProfile(3L, "C", 10, BatterProfilePreset.POWER),
            LineupExpectedRunsSimulator.presetProfile(4L, "D", 10, BatterProfilePreset.BALANCED),
            LineupExpectedRunsSimulator.presetProfile(5L, "E", 10, BatterProfilePreset.SPEED),
            LineupExpectedRunsSimulator.presetProfile(6L, "F", 10, BatterProfilePreset.POWER)
        )
        val top3 = LineupExpectedRunsSimulator.findBestLineups(
            battingOrder = mix,
            innings = 5,
            candidateCount = 30,
            evalSimulations = 200,
            finalSimulations = 400,
            seed = 42L
        )
        assertEquals(3, top3.size)
        assertEquals(listOf(1, 2, 3), top3.map { it.rank })
        assertTrue(top3[0].averageRuns >= top3[1].averageRuns)
        assertTrue(top3[1].averageRuns >= top3[2].averageRuns)
        val expectedIds = mix.map { it.playerId }.toSet()
        top3.forEach { cand ->
            assertEquals(expectedIds, cand.playerIds.toSet())
        }
        assertEquals(3, top3.map { it.playerIds }.distinct().size)
    }

    @Test
    fun extractBatterCountsFromRecords_includesManualStatsAndCombinesWithPitchRecords() {
        val myTeamId = 10L
        val oppTeamId = 20L
        val csvGame = com.example.baseballscoresheet.data.Game(
            id = 100L,
            date = "2026-05-01",
            homeTeamId = myTeamId,
            visitorTeamId = oppTeamId,
            location = "",
            memo = "相手A",
            isFinished = true,
            manualStats = com.example.baseballscoresheet.data.ManualGameStats(
                sourceLabel = "csv_import",
                batterLines = listOf(
                    com.example.baseballscoresheet.data.ManualBatterLine(
                        playerId = 1L,
                        pa = 2, // minimumRequiredPa(3)より小さいケースの安全補正確認
                        singles = 1,
                        doubles = 1,
                        walks = 1,
                        stolenBases = 2
                    ),
                    com.example.baseballscoresheet.data.ManualBatterLine(
                        playerId = 2L,
                        pa = 4,
                        triples = 1,
                        homeRuns = 1,
                        hbp = 1,
                        stolenBases = 1
                    )
                )
            )
        )
        val otherTeamCsvGame = com.example.baseballscoresheet.data.Game(
            id = 101L,
            date = "2026-05-02",
            homeTeamId = 99L,
            visitorTeamId = 98L,
            location = "",
            memo = "相手B",
            manualStats = com.example.baseballscoresheet.data.ManualGameStats(
                batterLines = listOf(
                    com.example.baseballscoresheet.data.ManualBatterLine(playerId = 1L, pa = 5, singles = 5)
                )
            )
        )
        val normalGame = com.example.baseballscoresheet.data.Game(
            id = 102L,
            date = "2026-05-03",
            homeTeamId = myTeamId,
            visitorTeamId = oppTeamId,
            location = "",
            memo = "相手C",
            isFinished = true
        )

        // 1. manualStats のみ（他チーム試合は除外）
        val manualOnly = LineupExpectedRunsSimulator.extractBatterCountsFromRecords(
            pitchRecords = emptyList(),
            games = listOf(csvGame, otherTeamCsvGame, normalGame),
            teamId = myTeamId
        )
        val p1Manual = checkNotNull(manualOnly[1L])
        assertEquals(3, p1Manual.pa)
        assertEquals(1, p1Manual.singles)
        assertEquals(1, p1Manual.doubles)
        assertEquals(1, p1Manual.walksAndHbp)
        assertEquals(2, p1Manual.stolenBases)

        val p2Manual = checkNotNull(manualOnly[2L])
        assertEquals(4, p2Manual.pa)
        assertEquals(1, p2Manual.triples)
        assertEquals(1, p2Manual.homeRuns)
        assertEquals(1, p2Manual.walksAndHbp)
        assertEquals(1, p2Manual.stolenBases)

        // 2. pitchRecords との合算
        val pitchRecord = com.example.baseballscoresheet.data.PitchRecord(
            id = 1L,
            gameId = 102L,
            inning = 1,
            isTop = false, // homeTeamId = myTeamId が攻撃
            batterId = 1L,
            pitcherId = 50L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "安打",
            playResultDetail = "単打",
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            eventType = com.example.baseballscoresheet.data.PitchRecord.EVENT_AT_BAT
        )
        val combined = LineupExpectedRunsSimulator.extractBatterCountsFromRecords(
            pitchRecords = listOf(pitchRecord),
            games = listOf(csvGame, otherTeamCsvGame, normalGame),
            teamId = myTeamId
        )
        val p1Combined = checkNotNull(combined[1L])
        assertEquals(4, p1Combined.pa)
        assertEquals(2, p1Combined.singles)
        assertEquals(1, p1Combined.doubles)
        assertEquals(1, p1Combined.walksAndHbp)
        assertEquals(2, p1Combined.stolenBases)

        val teamAvg = LineupExpectedRunsSimulator.buildTeamAverageProfile(combined)
        val resolvedP1 = LineupExpectedRunsSimulator.resolveBatterProfile(1L, "選手1", p1Combined, teamAvg)
        assertEquals(BatterProfileSource.PLAYER_STATS, resolvedP1.source)
        assertEquals(4, resolvedP1.plateAppearances)
    }

    @Test
    fun simulate_allObpOneZeroSteal_terminatesCleanly() {
        val walkOnly = (1..9).map { i ->
            BatterRunProfile(
                playerId = i.toLong(),
                playerName = "選手$i",
                plateAppearances = 10,
                singleRate = 0.0,
                doubleRate = 0.0,
                tripleRate = 0.0,
                homeRunRate = 0.0,
                walkRate = 1.0,
                stealRate = 0.0,
                source = BatterProfileSource.PLAYER_STATS
            )
        }
        val res = LineupExpectedRunsSimulator.simulate(
            battingOrder = walkOnly,
            innings = 5,
            simulations = 100,
            seed = 42L
        )
        assertTrue(res.averageRuns > 0.0)
        assertTrue(res.averageRuns <= (LineupExpectedRunsSimulator.MAX_PA_PER_INNING * 5).toDouble())
    }

    @Test
    fun simulate_changeRulesCapInningRuns() {
        val powerLineup = (1..9).map { i ->
            LineupExpectedRunsSimulator.presetProfile(
                playerId = i.toLong(),
                playerName = "打者$i",
                plateAppearances = 10,
                preset = BatterProfilePreset.POWER
            )
        }
        val noLimit = LineupExpectedRunsSimulator.simulate(
            battingOrder = powerLineup,
            innings = 5,
            simulations = 500,
            seed = 42L,
            rules = SimulationRules()
        )
        val fiveRunCap = LineupExpectedRunsSimulator.simulate(
            battingOrder = powerLineup,
            innings = 5,
            simulations = 500,
            seed = 42L,
            rules = SimulationRules(runsPerInningLimit = 5)
        )
        val batterAroundCap = LineupExpectedRunsSimulator.simulate(
            battingOrder = powerLineup,
            innings = 5,
            simulations = 500,
            seed = 42L,
            rules = SimulationRules(batterAroundChangeEnabled = true)
        )
        assertTrue(fiveRunCap.averageRuns <= noLimit.averageRuns + 0.01)
        assertTrue(fiveRunCap.averageRuns <= 25.0)
        assertTrue(batterAroundCap.averageRuns <= noLimit.averageRuns + 0.01)
    }

    @Test
    fun findBestLineups_respectsLockedSlots() {
        val lineup = (1..9).map { i ->
            val preset = when (i % 3) {
                0 -> BatterProfilePreset.POWER
                1 -> BatterProfilePreset.SPEED
                else -> BatterProfilePreset.BALANCED
            }
            LineupExpectedRunsSimulator.presetProfile(
                playerId = i.toLong(),
                playerName = "選手$i",
                plateAppearances = 10,
                preset = preset
            )
        }
        val locked = setOf(0, 3, 8)
        val top3 = LineupExpectedRunsSimulator.findBestLineups(
            battingOrder = lineup,
            innings = 5,
            candidateCount = 40,
            evalSimulations = 100,
            finalSimulations = 200,
            seed = 42L,
            rules = SimulationRules(runsPerInningLimit = 5),
            lockedSlotIndices = locked
        )
        assertTrue(top3.isNotEmpty())
        top3.forEach { cand ->
            locked.forEach { slotIdx ->
                assertEquals(lineup[slotIdx].playerId, cand.playerIds[slotIdx])
            }
        }
    }

    @Test
    fun formatDiff_handlesRoundingAndSigns() {
        assertEquals("±0.00点", LineupExpectedRunsSimulator.formatDiff(-0.001))
        assertEquals("±0.00点", LineupExpectedRunsSimulator.formatDiff(0.0))
        assertEquals("+0.01点", LineupExpectedRunsSimulator.formatDiff(0.005))
        assertEquals("-0.12点", LineupExpectedRunsSimulator.formatDiff(-0.12))
    }

    @Test
    fun resolveBatterProfile_onePaOneHomeRun_isHeavilySmoothedTowardPrior() {
        val prior = BatterRunProfile(
            playerId = -1L,
            playerName = "下位打線基準",
            plateAppearances = 30,
            singleRate = 0.14,
            doubleRate = 0.025,
            tripleRate = 0.005,
            homeRunRate = 0.005,
            walkRate = 0.09,
            stealRate = 0.06,
            source = BatterProfileSource.TEAM_AVERAGE
        )
        val rookieHr = RawBatterCounts(playerId = 10L, pa = 1, homeRuns = 1)
        val resolved = LineupExpectedRunsSimulator.resolveBatterProfile(10L, "新人", rookieHr, prior)
        assertTrue(resolved.homeRunRate < 0.08)
        assertTrue(resolved.homeRunRate > prior.homeRunRate)
        val total = resolved.singleRate + resolved.doubleRate + resolved.tripleRate +
            resolved.homeRunRate + resolved.walkRate + resolved.outRate
        assertEquals(1.0, total, 1e-6)
    }

    @Test
    fun buildTeamAverageProfile_usesLowerOrderPriorOverUpperOrderStars() {
        val counts = mapOf(
            1L to RawBatterCounts(
                playerId = 1L, pa = 30, singles = 20, homeRuns = 5,
                weightedPa = 30.0, weightedSingles = 20.0, weightedHomeRuns = 5.0
            ),
            7L to RawBatterCounts(
                playerId = 7L, pa = 12, singles = 2, walksAndHbp = 1,
                weightedPa = 12.0, weightedSingles = 2.0, weightedWalksAndHbp = 1.0,
                lowerOrderWeightedPa = 12.0, lowerOrderWeightedSingles = 2.0, lowerOrderWeightedWalksAndHbp = 1.0
            )
        )
        val prior = LineupExpectedRunsSimulator.buildTeamAverageProfile(counts)
        assertEquals(0.0, prior.homeRunRate, 1e-6)
        assertEquals(2.0 / 12.0, prior.singleRate, 1e-6)
        val rookie = LineupExpectedRunsSimulator.resolveBatterProfile(99L, "新入部員", RawBatterCounts(99L, pa = 0), prior)
        assertEquals(prior.singleRate, rookie.singleRate, 1e-6)
        assertEquals(prior.homeRunRate, rookie.homeRunRate, 1e-6)
    }

    @Test
    fun extractBatterCountsFromRecords_appliesTimeDecayWeights() {
        val myTeamId = 10L
        val oppTeamId = 20L
        val games = (1..25).map { idx ->
            com.example.baseballscoresheet.data.Game(
                id = idx.toLong(),
                date = "2026-05-${String.format(java.util.Locale.US, "%02d", idx)}",
                homeTeamId = myTeamId,
                visitorTeamId = oppTeamId,
                location = "",
                memo = "",
                isFinished = true
            )
        }
        // game 25 = 最新 (index 0 -> weight 1.0), game 1 = 最古 (index 24 -> weight 0.4)
        val recentRecord = com.example.baseballscoresheet.data.PitchRecord(
            id = 1L, gameId = 25L, inning = 1, isTop = false, batterId = 1L, pitcherId = 50L,
            pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打",
            playResultDetail = "単打", runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = com.example.baseballscoresheet.data.PitchRecord.EVENT_AT_BAT
        )
        val oldRecord = com.example.baseballscoresheet.data.PitchRecord(
            id = 2L, gameId = 1L, inning = 1, isTop = false, batterId = 2L, pitcherId = 50L,
            pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打",
            playResultDetail = "単打", runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = com.example.baseballscoresheet.data.PitchRecord.EVENT_AT_BAT
        )
        val fillerRecords = (2..24).map { gid ->
            com.example.baseballscoresheet.data.PitchRecord(
                id = (100 + gid).toLong(), gameId = gid.toLong(), inning = 1, isTop = false,
                batterId = 3L, pitcherId = 50L, pitchNumberInAtBat = 1, pitchResult = "インプレイ",
                playResultType = "アウト", playResultDetail = "ゴロ",
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = com.example.baseballscoresheet.data.PitchRecord.EVENT_AT_BAT
            )
        }
        val counts = LineupExpectedRunsSimulator.extractBatterCountsFromRecords(
            pitchRecords = listOf(recentRecord, oldRecord) + fillerRecords,
            games = games,
            teamId = myTeamId
        )
        assertEquals(1.0, checkNotNull(counts[1L]).weightedPa, 1e-6)
        assertEquals(0.4, checkNotNull(counts[2L]).weightedPa, 1e-6)
    }

    @Test
    fun resolveBatterProfile_normalizesAllProbabilitiesToUnitSum() {
        val extreme = RawBatterCounts(
            playerId = 5L, pa = 50, singles = 25, doubles = 15, triples = 10, homeRuns = 10, walksAndHbp = 20, stolenBases = 30
        )
        val prior = LineupExpectedRunsSimulator.buildTeamAverageProfile(emptyMap())
        val resolved = LineupExpectedRunsSimulator.resolveBatterProfile(5L, "強打者", extreme, prior)
        val allRates = listOf(
            resolved.singleRate, resolved.doubleRate, resolved.tripleRate,
            resolved.homeRunRate, resolved.walkRate, resolved.outRate
        )
        allRates.forEach { assertTrue(it in 0.0..1.0) }
        assertTrue(resolved.stealRate in 0.0..0.45)
        assertEquals(1.0, allRates.sum(), 1e-6)
    }

    @Test
    fun xRunChangeLimit_3_4_6_7_capsInningRunsCorrectly() {
        val monsterLineup = (1L..9L).map { id ->
            BatterRunProfile(
                playerId = id,
                playerName = "強打$id",
                plateAppearances = 30,
                singleRate = 0.2,
                doubleRate = 0.2,
                tripleRate = 0.1,
                homeRunRate = 0.4,
                walkRate = 0.1,
                stealRate = 0.0,
                source = BatterProfileSource.PLAYER_STATS
            )
        }
        val expectedResults = listOf(3, 4, 6, 7).map { limit ->
            val res = LineupExpectedRunsSimulator.simulate(
                battingOrder = monsterLineup,
                innings = 1,
                simulations = 300,
                seed = 77L,
                rules = SimulationRules(runsPerInningLimit = limit)
            )
            limit to res.averageRuns
        }
        expectedResults.forEach { (limit, avgRuns) ->
            assertTrue(
                "${limit}点交代時の1イニング平均得点は上限以下近傍であること: $avgRuns",
                avgRuns <= limit + 3.01 // 満塁本塁打によるオーバーラン許容（limit-1点＋満塁HR=limit+3）
            )
        }
        assertTrue("3点交代 < 4点交代 < 6点交代 < 7点交代",
            expectedResults[0].second < expectedResults[1].second &&
                expectedResults[1].second < expectedResults[2].second &&
                expectedResults[2].second < expectedResults[3].second
        )
    }

    @Test
    fun findBestLineups_supports1000CandidatesAndCapsFactorialWhenFewUnlocked() {
        val lineup = (1L..9L).map { id ->
            BatterRunProfile(
                playerId = id,
                playerName = "選手$id",
                plateAppearances = 20,
                singleRate = 0.15 + id * 0.01,
                doubleRate = 0.04,
                tripleRate = 0.01,
                homeRunRate = 0.02,
                walkRate = 0.10,
                stealRate = 0.08,
                source = BatterProfileSource.PLAYER_STATS
            )
        }
        // 未固定3枠のみ（3! = 6通りでキャップされること）
        var maxTotalSeen = 0
        val lockedSix = setOf(0, 1, 2, 3, 4, 5)
        val topFew = LineupExpectedRunsSimulator.findBestLineups(
            battingOrder = lineup,
            innings = 5,
            candidateCount = 1_000,
            evalSimulations = 100,
            finalSimulations = 200,
            seed = 42L,
            lockedSlotIndices = lockedSix,
            onProgress = { _, _, total -> if (total > maxTotalSeen) maxTotalSeen = total }
        )
        assertTrue("未固定3枠時は候補数が3!=6以内にキャップされること: $maxTotalSeen", maxTotalSeen <= 12)
        assertTrue(topFew.isNotEmpty())
        topFew.forEach { cand ->
            lockedSix.forEach { slot -> assertEquals(lineup[slot].playerId, cand.playerIds[slot]) }
        }

        // 1000通り要求でも正常完走すること
        val top1000 = LineupExpectedRunsSimulator.findBestLineups(
            battingOrder = lineup,
            innings = 5,
            candidateCount = 1_000,
            evalSimulations = 100,
            finalSimulations = 200,
            seed = 42L
        )
        assertEquals(3, top1000.size)
    }

    @Test
    fun slgEstimate_clampsTo0To4_andTeamAverageScopesPaLabel() {
        val extreme = BatterRunProfile(
            playerId = 1L, playerName = "X", plateAppearances = 10,
            singleRate = 0.0, doubleRate = 0.0, tripleRate = 0.0, homeRunRate = 1.0,
            walkRate = 0.5, stealRate = 0.0, source = BatterProfileSource.PRESET
        )
        assertTrue(extreme.slgEstimate in 0.0..4.0)

        val avg = LineupExpectedRunsSimulator.buildTeamAverageProfile(
            countsMap = mapOf(
                1L to RawBatterCounts(playerId = 1L, pa = 5, walksAndHbp = 2),
                99L to RawBatterCounts(playerId = 99L, pa = 50, walksAndHbp = 5)
            ),
            teamPlayerIds = setOf(1L)
        )
        assertEquals(5, avg.plateAppearances)
    }

    @Test
    fun findBestLineups_handlesDuplicateProfilesWithoutCrash_andPreservesAb() {
        val dup = BatterRunProfile(
            playerId = 1L, playerName = "同名", plateAppearances = 10,
            singleRate = 0.25, doubleRate = 0.05, tripleRate = 0.01, homeRunRate = 0.02,
            walkRate = 0.10, stealRate = 0.10, source = BatterProfileSource.PRESET
        )
        val lineup = (1..9).map { i -> dup.copy(playerId = i.toLong()) }
        val ranked = LineupExpectedRunsSimulator.findBestLineups(
            battingOrder = lineup,
            innings = 3,
            candidateCount = 20,
            evalSimulations = 100,
            finalSimulations = 200,
            seed = 7L
        )
        assertTrue(ranked.isNotEmpty())

        // RawBatterCounts が ab を明示保持していること
        val countsWithSac = RawBatterCounts(playerId = 1L, pa = 10, walksAndHbp = 2, ab = 6)
        assertEquals(6, countsWithSac.ab)
    }

    @Test
    fun simulate_limitsStealAttemptToOncePerFirstBaseReach() {
        // 全員四球率1.0・盗塁率0.45のとき、1塁出塁ごとの盗塁試行が1回に制限されても正常終了・得点発生
        val lineup = (1..9).map { i ->
            BatterRunProfile(
                playerId = i.toLong(), playerName = "走者$i", plateAppearances = 20,
                singleRate = 0.0, doubleRate = 0.0, tripleRate = 0.0, homeRunRate = 0.0,
                walkRate = 1.0, stealRate = 0.45, source = BatterProfileSource.PLAYER_STATS
            )
        }
        val res = LineupExpectedRunsSimulator.simulate(
            battingOrder = lineup,
            innings = 5,
            simulations = 300,
            seed = 99L
        )
        assertTrue(res.averageRuns > 0.0)
    }
}
