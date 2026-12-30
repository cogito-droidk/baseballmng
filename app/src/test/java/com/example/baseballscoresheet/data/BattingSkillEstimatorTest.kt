package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.setup.LineupExpectedRunsSimulator
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BattingSkillEstimatorTest {

    private fun testPlayer(id: Long, name: String = "選手$id"): Player = Player(
        id = id,
        teamId = 10L,
        name = name,
        kana = "せんしゅ",
        defaultUniformNumber = id.toInt(),
        throwBat = "右投右打",
        defaultPosition = "センター",
        grade = "6年"
    )

    private fun testGame(id: Long, date: String, homeTeamId: Long = 10L, visitorTeamId: Long = 20L): Game = Game(
        id = id,
        date = date,
        homeTeamId = homeTeamId,
        visitorTeamId = visitorTeamId,
        location = "市民球場",
        memo = "",
        isFinished = true
    )

    private fun testRecord(
        id: Long,
        gameId: Long,
        batterId: Long,
        battingOrder: Int,
        detail: String,
        playResultType: String = "安打",
        isTop: Boolean = false
    ): PitchRecord = PitchRecord(
        id = id,
        gameId = gameId,
        inning = 1,
        isTop = isTop,
        batterId = batterId,
        pitcherId = 99L,
        pitchNumberInAtBat = 1,
        pitchResult = "インプレイ",
        playResultType = playResultType,
        playResultDetail = detail,
        runnerStatusBefore = "000",
        runnerStatusAfter = "000",
        battingOrder = battingOrder
    )

    @Test
    fun oneAtBatOneHomeRun_regressesTowardPriorAndPowerRegressesMoreThanContact() {
        val player = testPlayer(1L, "一発太郎")
        val batterStats = BatterStats(
            playerId = 1L,
            playerName = player.name,
            uniformNumber = 1,
            games = 1,
            pa = 1,
            ab = 1,
            hits = 1,
            singles = 0,
            doubles = 0,
            triples = 0,
            homeRuns = 1,
            walks = 0,
            hbp = 0,
            strikeouts = 0,
            runs = 1,
            rbi = 1,
            stolenBases = 0,
            sacHits = 0,
            sacFlies = 0
        )
        val input = PlayerAbilityInput(
            player = player,
            batterStats = batterStats,
            gamesPlayed = 1,
            lowerOrderPrior = LowerOrderPrior.DEFAULT
        )
        val radar = PlayerAbilityCalculator.computeRadar(input)

        assertTrue("1打数1本塁打でもミートはS(90以上)にならない: ${radar.contact}", radar.contact < AbilityGrade.S.minScore)
        assertTrue("1打数1本塁打でもパワーはS(90以上)にならない: ${radar.power}", radar.power < AbilityGrade.S.minScore)
        assertTrue("1打席は isLowSample == true になること", radar.isLowSample)
        assertEquals(1, radar.samplePlateAppearances)

        // M_ABILITY_POWER (25.0) は M_ABILITY_CONTACT (12.0) より強く基準値へ回帰する
        val contactSmoothed = BattingSkillEstimator.smoothRate(1.0, 1.0, BattingSkillEstimator.M_ABILITY_CONTACT, LowerOrderPrior.DEFAULT.avg)
        val powerSmoothed = BattingSkillEstimator.smoothRate(1.0, 1.0, BattingSkillEstimator.M_ABILITY_POWER, LowerOrderPrior.DEFAULT.avg)
        val contactGap = contactSmoothed - LowerOrderPrior.DEFAULT.avg
        val powerGap = powerSmoothed - LowerOrderPrior.DEFAULT.avg
        assertTrue(
            "パワー(M=25)の方がミート(M=12)より基準値に強く引き戻されること ($powerGap < $contactGap)",
            powerGap < contactGap
        )

        // モンテカルロ側でも1打席1本塁打の本塁打率が100%にならない
        val simCounts = LineupExpectedRunsSimulator.fromBatterStats(listOf(batterStats))
        val priorProfile = LineupExpectedRunsSimulator.buildTeamAverageProfile(emptyMap())
        val simProfile = LineupExpectedRunsSimulator.resolveBatterProfile(
            playerId = 1L,
            playerName = player.name,
            counts = simCounts[1L],
            teamAverage = priorProfile
        )
        assertTrue("本塁打率が1.0未満に平滑化されること: ${simProfile.homeRunRate}", simProfile.homeRunRate < 0.15)
    }

    @Test
    fun rookieWithLowPa_usesLowerOrderPriorAndFlagsLowSample() {
        val games = listOf(testGame(1L, "2026-05-01"))
        val records = mutableListOf<PitchRecord>()
        var recId = 1L
        // 上位打線（1〜3番）: 高打率スター
        repeat(6) {
            records += testRecord(recId++, 1L, batterId = 101L, battingOrder = 1, detail = "本塁打")
            records += testRecord(recId++, 1L, batterId = 102L, battingOrder = 2, detail = "二塁打")
        }
        // 下位打線（7〜9番）: 加重打席 12 (>= 10.0) の控えめな成績（単打1・凡退11）
        repeat(11) {
            records += testRecord(recId++, 1L, batterId = 201L, battingOrder = 7, detail = "ゴロ", playResultType = "アウト")
        }
        records += testRecord(recId++, 1L, batterId = 202L, battingOrder = 8, detail = "単打", playResultType = "安打")

        val countsMap = BattingSkillEstimator.aggregateFromRecords(records, games, teamId = 10L)
        val prior = BattingSkillEstimator.computeLowerOrderPrior(countsMap)
        assertEquals("下位打線基準", prior.sourceLabel)
        assertTrue("下位打線加重打席が10以上であること", prior.lowerOrderWeightedPa >= BattingSkillEstimator.MIN_LOWER_ORDER_WEIGHTED_PA)
        assertTrue("下位打線基準打率が上位打線(1.000)より大幅に低いこと: ${prior.avg}", prior.avg < 0.25)

        val rookieInput = PlayerAbilityInput(
            player = testPlayer(301L, "新人"),
            batterStats = BatterStats(playerId = 301L, playerName = "新人", uniformNumber = 30),
            gamesPlayed = 1,
            weightedCounts = countsMap[301L],
            lowerOrderPrior = prior
        )
        val rookieRadar = PlayerAbilityCalculator.computeRadar(rookieInput)
        assertTrue("0〜3打席の新入部員は isLowSample == true", rookieRadar.isLowSample)
        assertEquals(0, rookieRadar.samplePlateAppearances)
    }

    @Test
    fun timeDecay_weightsRecentGamesHigherThanOlderGames() {
        val games = (1..25).map { idx ->
            val date = String.format(Locale.US, "2026-%02d-%02d", (idx - 1) / 28 + 1, ((idx - 1) % 28) + 1)
            testGame(idx.toLong(), date)
        }
        // 最新試合(id=25): 1打席単打 (weight = 1.0)
        // 最古試合(id=1): 1打席凡退 (weight = 0.4)
        val records = listOf(
            testRecord(1L, gameId = 25L, batterId = 1L, battingOrder = 3, detail = "単打", playResultType = "安打"),
            testRecord(2L, gameId = 1L, batterId = 1L, battingOrder = 3, detail = "ゴロ", playResultType = "アウト")
        )
        // その他の試合にチーム別選手のダミー打席を入れて25試合すべて対象にする
        val dummyRecords = (2L..24L).map { gid ->
            testRecord(100L + gid, gameId = gid, batterId = 2L, battingOrder = 4, detail = "ゴロ", playResultType = "アウト")
        }

        val decayed = BattingSkillEstimator.aggregateFromRecords(records + dummyRecords, games, teamId = 10L, useTimeDecay = true)
        val undecayed = BattingSkillEstimator.aggregateFromRecords(records + dummyRecords, games, teamId = 10L, useTimeDecay = false)

        val dAcc = requireNotNull(decayed[1L])
        val uAcc = requireNotNull(undecayed[1L])
        assertEquals(2, dAcc.rawPa)
        assertEquals(1.4, dAcc.weightedPa, 1e-6)
        assertEquals(1.0, dAcc.weightedHits, 1e-6)
        assertTrue("時間減衰ON時の加重打率がOFF時より高いこと", (dAcc.weightedHits / dAcc.weightedPa) > (uAcc.weightedHits / uAcc.weightedPa))
    }

    @Test
    fun smoothRate_handlesZeroDenominatorAndExtremeValuesSafely() {
        assertEquals(0.25, BattingSkillEstimator.smoothRate(0.0, 0.0, 0.0, 0.25), 1e-9)
        assertEquals(1.0, BattingSkillEstimator.smoothRate(100.0, 1.0, 0.0, 0.20), 1e-9)
        assertEquals(0.0, BattingSkillEstimator.smoothRate(-5.0, 10.0, 10.0, -0.5), 1e-9)
        assertFalse(BattingSkillEstimator.smoothRate(Double.NaN, Double.NaN, 10.0, 0.2).isNaN())
    }

    @Test
    fun statsCalculatorRawStats_areNotAffectedByBayesianSmoothing() {
        val game = testGame(1L, "2026-05-01")
        val team = Team(id = 10L, name = "自チーム", abbreviation = "自", isMyTeam = true)
        val opp = Team(id = 20L, name = "相手", abbreviation = "相", isMyTeam = false)
        val player = testPlayer(1L, "一発太郎")
        val rec = testRecord(1L, gameId = 1L, batterId = 1L, battingOrder = 4, detail = "本塁打", playResultType = "安打")
        val snapshot = StatsCalculator.calculate(
            teams = listOf(team, opp),
            players = listOf(player),
            games = listOf(game),
            pitchRecords = listOf(rec),
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val row = snapshot.batters.first { it.playerId == 1L }
        assertEquals(1, row.pa)
        assertEquals(1, row.ab)
        assertEquals(1, row.hits)
        assertEquals(1, row.homeRuns)
        assertEquals(1.0, row.avg ?: 0.0, 1e-6)
    }

    @Test
    fun smoothRate_allowsValuesAboveOneWhenMaxValueProvided() {
        val slgSmoothed = BattingSkillEstimator.smoothRate(
            weightedSuccesses = 40.0,
            weightedTrials = 20.0,
            dummyTrials = 5.0,
            priorRate = 0.40,
            maxValue = 4.0
        )
        assertTrue("SLG平滑化結果が1.0を超えて保持されること: $slgSmoothed", slgSmoothed > 1.0)

        val isoSmoothed = BattingSkillEstimator.smoothRate(
            weightedSuccesses = 30.0,
            weightedTrials = 15.0,
            dummyTrials = 5.0,
            priorRate = 0.20,
            maxValue = 3.0
        )
        assertTrue("ISO平滑化結果が1.0を超えて保持されること: $isoSmoothed", isoSmoothed > 1.0)

        val sbPerGame = BattingSkillEstimator.smoothRate(
            weightedSuccesses = 25.0,
            weightedTrials = 10.0,
            dummyTrials = 5.0,
            priorRate = 0.20,
            maxValue = 4.0
        )
        assertTrue("1試合盗塁数が1.0を超えて保持されること: $sbPerGame", sbPerGame > 1.0)
    }

    @Test
    fun dualPlayerWithEnoughBattingAndShortPitching_isNotLowSample() {
        val player = testPlayer(7L, "二刀流")
        val batterStats = BatterStats(
            playerId = 7L,
            playerName = player.name,
            uniformNumber = 7,
            games = 10,
            pa = 40,
            ab = 35,
            hits = 14,
            singles = 10,
            doubles = 3,
            triples = 1,
            homeRuns = 0,
            walks = 5,
            hbp = 0,
            strikeouts = 4,
            runs = 8,
            rbi = 7,
            stolenBases = 6,
            sacHits = 0,
            sacFlies = 0
        )
        val pitcherStats = PitcherStats(
            playerId = 7L,
            playerName = player.name,
            uniformNumber = 7,
            games = 1,
            outsRecorded = 3, // 1.0 IP (< 3.0 IP)
            pitchCount = 18,
            hitsAllowed = 1,
            runsAllowed = 0,
            earnedRuns = 0,
            strikeouts = 1,
            walks = 0,
            hbp = 0
        )
        val radar = PlayerAbilityCalculator.computeRadar(
            PlayerAbilityInput(
                player = player,
                batterStats = batterStats,
                pitcherStats = pitcherStats,
                gamesPlayed = 10,
                lowerOrderPrior = LowerOrderPrior.DEFAULT
            )
        )
        assertTrue("投手軸になっても打撃40打席あれば isLowSample == false", !radar.isLowSample)
        assertEquals(40, radar.samplePlateAppearances)
    }

    @Test
    fun weightedOps_usesObpDenomExcludingSacHit_andPriorHandlesHighWalkAndSmallReach() {
        // PA=10, AB=7, H=3, BB=1, SH=2 -> OBP分母=8 (SH除外), OBP=4/8=0.500, SLG=3/7
        val counts = WeightedBatterCounts(
            playerId = 1L,
            rawPa = 10,
            rawAb = 7,
            rawSingles = 3,
            rawWalksAndHbp = 1,
            weightedObpDenom = 8.0
        )
        val expectedOps = (4.0 / 8.0) + (3.0 / 7.0)
        assertEquals(expectedOps, counts.weightedOps, 1e-6)

        // 高四球グループ（AB=1, H=1, BB=9）で打率・長打率が0.85*PAに薄められず 1.0 を保つこと
        val highWalk = WeightedBatterCounts(
            playerId = 2L,
            rawPa = 10,
            rawAb = 1,
            rawSingles = 1,
            rawWalksAndHbp = 9,
            weightedPa = 10.0,
            weightedAb = 1.0,
            weightedSingles = 1.0,
            weightedWalksAndHbp = 9.0,
            weightedObpDenom = 10.0,
            lowerOrderWeightedPa = 10.0,
            lowerOrderWeightedAb = 1.0,
            lowerOrderWeightedSingles = 1.0,
            lowerOrderWeightedWalksAndHbp = 9.0,
            lowerOrderWeightedObpDenom = 10.0
        )
        val prior = BattingSkillEstimator.computeLowerOrderPrior(mapOf(2L to highWalk))
        assertEquals(1.0, prior.avg, 1e-6)
        assertEquals(1.0, prior.slg, 1e-6)
    }

    @Test
    fun aggregateFromRecords_manualLinesIncludeSacFliesInObpDenomAndOps() {
        val manualLine = ManualBatterLine(
            playerId = 5L,
            pa = 10,
            singles = 3,
            walks = 1,
            sacFlies = 2
        )
        val game = testGame(id = 100L, date = "2026-06-01").copy(
            manualStats = ManualGameStats(batterLines = listOf(manualLine))
        )
        val counts = BattingSkillEstimator.aggregateFromRecords(
            pitchRecords = emptyList(),
            games = listOf(game),
            teamId = 10L,
            useTimeDecay = false
        ).getValue(5L)

        // PA=10, AB=7, H=3, BB=1, SF=2 -> OBP分母=10 (AB+BB+SF), OBP=4/10=0.4, SLG=3/7
        assertEquals(7.0, counts.weightedAb, 1e-6)
        assertEquals(10.0, counts.weightedObpDenom, 1e-6)
        assertEquals((4.0 / 10.0) + (3.0 / 7.0), counts.weightedOps, 1e-6)
    }

    @Test
    fun aggregateFromRecords_allowsGuestNegativeId_excludesUnfinished_andPreventsDoubleCount() {
        val finishedGame = testGame(id = 200L, date = "2026-06-02").copy(
            isFinished = true,
            manualStats = ManualGameStats(
                batterLines = listOf(ManualBatterLine(playerId = -1001L, pa = 5, singles = 5))
            )
        )
        val unfinishedGame = testGame(id = 201L, date = "2026-06-03").copy(
            isFinished = false,
            manualStats = ManualGameStats(
                batterLines = listOf(ManualBatterLine(playerId = 5L, pa = 4, singles = 2))
            )
        )
        val guestRecord = PitchRecord(
            id = 1L,
            gameId = 200L,
            inning = 1,
            isTop = false,
            batterId = -1001L,
            pitcherId = 99L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "安打",
            playResultDetail = "単打",
            outsBefore = 0,
            outsRecorded = 0,
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT
        )
        val unfinishedRecord = guestRecord.copy(id = 2L, gameId = 201L, batterId = 5L)

        val result = BattingSkillEstimator.aggregateFromRecords(
            pitchRecords = listOf(guestRecord, unfinishedRecord),
            games = listOf(finishedGame, unfinishedGame),
            teamId = 10L,
            useTimeDecay = false
        )

        val guestCounts = result.getValue(-1001L)
        assertEquals(1, guestCounts.rawPa)
        assertEquals(1, guestCounts.rawSingles)
        assertEquals(null, result[5L])
    }
}
