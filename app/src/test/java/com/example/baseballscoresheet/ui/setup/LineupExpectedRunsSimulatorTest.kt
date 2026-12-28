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
}
