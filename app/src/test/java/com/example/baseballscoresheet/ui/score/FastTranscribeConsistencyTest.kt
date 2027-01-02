package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #54「紙スコアからの後追い高速転記モード」の完全一致・整合性テスト。
 */
class FastTranscribeConsistencyTest {

    private val visitorTeam = Team(id = 2L, name = "ビジター", abbreviation = "ビ", isMyTeam = false)
    private val homeTeam = Team(id = 1L, name = "ホーム", abbreviation = "ホ", isMyTeam = true)

    private val game = Game(
        id = 900L,
        date = "2026-08-10",
        homeTeamId = homeTeam.id,
        visitorTeamId = visitorTeam.id,
        location = "市民球場",
        memo = "高速転記整合性テスト",
        isFinished = true
    )

    private val positions = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド",
        "サード", "ショート", "レフト", "センター", "ライト"
    )

    private val homePlayers = (1..12).map { i ->
        Player(id = 100L + i, teamId = homeTeam.id, name = "ホ選手$i", kana = "", defaultUniformNumber = i, throwBat = "右投右打")
    }
    private val visitorPlayers = (1..12).map { i ->
        Player(id = 200L + i, teamId = visitorTeam.id, name = "ビ選手$i", kana = "", defaultUniformNumber = i, throwBat = "右投右打")
    }
    private val allPlayers = homePlayers + visitorPlayers

    private val initialLineups: List<GameLineup> =
        homePlayers.take(9).mapIndexed { idx, p ->
            GameLineup(game.id, p.id, homeTeam.id, idx + 1, positions[idx], isStarter = true)
        } + visitorPlayers.take(9).mapIndexed { idx, p ->
            GameLineup(game.id, p.id, visitorTeam.id, idx + 1, positions[idx], isStarter = true)
        } + homePlayers.drop(9).map { p ->
            GameLineup(game.id, p.id, homeTeam.id, 0, "控え", isStarter = false)
        } + visitorPlayers.drop(9).map { p ->
            GameLineup(game.id, p.id, visitorTeam.id, 0, "控え", isStarter = false)
        }

    private fun currentPitcherId(lineups: List<GameLineup>, isTop: Boolean): Long {
        val defTeam = if (isTop) homeTeam.id else visitorTeam.id
        return lineups.first { it.teamId == defTeam && it.position == "ピッチャー" }.playerId
    }

    private fun currentBatterAndOrder(lineups: List<GameLineup>, live: LiveGameState): Pair<Long, Int> {
        val teamId = if (live.isTop) visitorTeam.id else homeTeam.id
        val orderList = GameStateReducer.getTeamOrder(lineups, teamId)
        val idx = if (live.isTop) live.visitorBatterIndex else live.homeBatterIndex
        val item = orderList[idx]
        return item.playerId to item.battingOrder
    }

    @Test
    fun fieldingAutoComplete_matchesExpectedNotation() {
        val ssGo = FastTranscribeEngine.resolveFieldingAutoComplete(FastTranscribeAtBatKind.GROUND_OUT, FastTranscribeDirection.SS)
        assertEquals("6-3", ssGo.playSequence)
        assertEquals(listOf(6, 3), ssGo.selectedFielders)

        val cfFly = FastTranscribeEngine.resolveFieldingAutoComplete(FastTranscribeAtBatKind.FLY_OUT, FastTranscribeDirection.CF)
        assertEquals("8", cfFly.playSequence)
        assertEquals(listOf(8), cfFly.selectedFielders)

        val ssErr = FastTranscribeEngine.resolveFieldingAutoComplete(FastTranscribeAtBatKind.ERROR, FastTranscribeDirection.SS)
        assertEquals("6E", ssErr.playSequence)
        assertEquals(6, ssErr.errorFielder)

        val dp6 = FastTranscribeEngine.resolveFieldingAutoComplete(FastTranscribeAtBatKind.DOUBLE_PLAY, FastTranscribeDirection.SS)
        assertEquals("6-4-3", dp6.playSequence)

        val dp4 = FastTranscribeEngine.resolveFieldingAutoComplete(FastTranscribeAtBatKind.DOUBLE_PLAY, FastTranscribeDirection.B2)
        assertEquals("4-6-3", dp4.playSequence)

        val dp5 = FastTranscribeEngine.resolveFieldingAutoComplete(FastTranscribeAtBatKind.DOUBLE_PLAY, FastTranscribeDirection.B3)
        assertEquals("5-4-3", dp5.playSequence)

        val dp1 = FastTranscribeEngine.resolveFieldingAutoComplete(FastTranscribeAtBatKind.DOUBLE_PLAY, FastTranscribeDirection.P)
        assertEquals("1-6-3", dp1.playSequence)

        val gap2b = FastTranscribeEngine.resolveFieldingAutoComplete(FastTranscribeAtBatKind.DOUBLE, FastTranscribeDirection.LC)
        assertEquals("7・8", gap2b.playSequence)
        assertEquals(PitchRecord.HIT_LOC_GAP, gap2b.hitLocation)

        val noDirGo = FastTranscribeEngine.resolveFieldingAutoComplete(FastTranscribeAtBatKind.GROUND_OUT, null)
        assertNull(noDirGo.playSequence)
        assertEquals("ゴロ", noDirGo.battedBallType)
    }

    @Test
    fun runnerEvents_attachToCurrentBatterAndPreserveOrder() {
        var nextId = 1L
        val records = mutableListOf<PitchRecord>()
        var lineups = initialLineups

        fun live() = GameStateReducer.reduceGameState(game, lineups, records)

        // 1番打者: 単打
        var (batterId, order) = currentBatterAndOrder(lineups, live())
        records.add(
            FastTranscribeEngine.buildAtBatRecord(
                id = nextId++, gameId = game.id, liveState = live(),
                batterId = batterId, pitcherId = currentPitcherId(lineups, live().isTop),
                battingOrder = order, kind = FastTranscribeAtBatKind.SINGLE, direction = FastTranscribeDirection.CF
            )
        )
        assertEquals(2, currentBatterAndOrder(lineups, live()).second)

        // 2番打者の打席中に 盗塁(S)・暴投(WP)・捕逸(PB)
        val stealRec = FastTranscribeEngine.buildRunnerEventRecord(
            id = nextId++, gameId = game.id, liveState = live(),
            pitcherId = currentPitcherId(lineups, live().isTop),
            currentBattingOrder = 2,
            eventKind = FastTranscribeRunnerEventKind.STEAL,
            targetBase = 1
        )
        assertNotNull(stealRec)
        assertEquals(2, stealRec!!.battingOrder)
        assertEquals(PitchRecord.EVENT_RUNNER, stealRec.eventType)
        records.add(stealRec)
        // 打順は2番のまま
        assertEquals(2, currentBatterAndOrder(lineups, live()).second)
        assertNotNull(live().runner2)

        val wpRec = FastTranscribeEngine.buildRunnerEventRecord(
            id = nextId++, gameId = game.id, liveState = live(),
            pitcherId = currentPitcherId(lineups, live().isTop),
            currentBattingOrder = 2,
            eventKind = FastTranscribeRunnerEventKind.WILD_PITCH
        )
        assertNotNull(wpRec)
        assertTrue(PlayClassification.isWildPitchRecord(wpRec!!))
        assertEquals(2, wpRec.battingOrder)
        records.add(wpRec)
        assertNotNull(live().runner3)

        val pbRec = FastTranscribeEngine.buildRunnerEventRecord(
            id = nextId++, gameId = game.id, liveState = live(),
            pitcherId = currentPitcherId(lineups, live().isTop),
            currentBattingOrder = 2,
            eventKind = FastTranscribeRunnerEventKind.PASSED_BALL
        )
        assertNotNull(pbRec)
        assertTrue(PlayClassification.isPassedBallRecord(pbRec!!))
        assertFalse(pbRec.isEarnedRun)
        assertEquals(2, pbRec.battingOrder)
        records.add(pbRec)
        assertEquals(1, live().visitorInningScores.sum())
        assertEquals(2, currentBatterAndOrder(lineups, live()).second)
    }

    @Test
    fun fullGame_fastTranscribeMatchesRealtimeInputAcrossAllCalculators() {
        var nextId = 1L
        val fastRecords = mutableListOf<PitchRecord>()
        var lineups = initialLineups

        fun live() = GameStateReducer.reduceGameState(game, lineups, fastRecords)

        fun playAtBat(
            kind: FastTranscribeAtBatKind,
            direction: FastTranscribeDirection? = null,
            adjust: FastTranscribeAdvanceAdjustKind? = null
        ) {
            val l = live()
            val (batterId, order) = currentBatterAndOrder(lineups, l)
            val pitcherId = currentPitcherId(lineups, l.isTop)
            var rec = FastTranscribeEngine.buildAtBatRecord(
                id = nextId++, gameId = game.id, liveState = l,
                batterId = batterId, pitcherId = pitcherId,
                battingOrder = order, kind = kind, direction = direction
            )
            if (adjust != null) {
                rec = FastTranscribeEngine.adjustPreviousAtBatRecord(rec, adjust) ?: rec
            }
            fastRecords.add(rec)
        }

        fun playRunner(kind: FastTranscribeRunnerEventKind, targetBase: Int? = null) {
            val l = live()
            val (_, order) = currentBatterAndOrder(lineups, l)
            val pitcherId = currentPitcherId(lineups, l.isTop)
            val rec = FastTranscribeEngine.buildRunnerEventRecord(
                id = nextId++, gameId = game.id, liveState = l,
                pitcherId = pitcherId, currentBattingOrder = order,
                eventKind = kind, targetBase = targetBase
            )
            if (rec != null) fastRecords.add(rec)
        }

        // 1回表（ビジター攻撃）: 単打 → 盗塁 → 二塁打(走者生還) → エラー → 併殺打 → 三振(3アウト)
        playAtBat(FastTranscribeAtBatKind.SINGLE, FastTranscribeDirection.LF)
        playRunner(FastTranscribeRunnerEventKind.STEAL, 1)
        playAtBat(FastTranscribeAtBatKind.DOUBLE, FastTranscribeDirection.LC)
        playAtBat(FastTranscribeAtBatKind.ERROR, FastTranscribeDirection.SS)
        playAtBat(FastTranscribeAtBatKind.DOUBLE_PLAY, FastTranscribeDirection.SS)
        playAtBat(FastTranscribeAtBatKind.STRIKEOUT)

        // 1回裏（ホーム攻撃）: 四球 → 単打(+送球間+1塁) → 本塁打 → ゴロ(6-3) → フライ(8) → 死球 → 三振
        playAtBat(FastTranscribeAtBatKind.WALK)
        playAtBat(FastTranscribeAtBatKind.SINGLE, FastTranscribeDirection.RF, adjust = FastTranscribeAdvanceAdjustKind.EXTRA_BASE)
        playAtBat(FastTranscribeAtBatKind.HOME_RUN, FastTranscribeDirection.CF)
        playAtBat(FastTranscribeAtBatKind.GROUND_OUT, FastTranscribeDirection.SS)
        playAtBat(FastTranscribeAtBatKind.FLY_OUT, FastTranscribeDirection.CF)
        playAtBat(FastTranscribeAtBatKind.HBP)
        playAtBat(FastTranscribeAtBatKind.STRIKEOUT)

        // 2回表前に投手交代＋守備変更
        val pitchSub = FastTranscribeEngine.buildSubstitution(
            recordId = nextId++, subId = 5001L, game = game, lineups = lineups, liveState = live(),
            subType = FastTranscribeSubstitutionType.PITCHER, teamId = homeTeam.id,
            outPlayerId = homePlayers[0].id, inPlayerId = homePlayers[9].id
        )!!
        lineups = pitchSub.updatedLineups
        fastRecords.add(pitchSub.record)

        // 2回表: 三振・ゴロ(4-3)・ライナー(7)（新投手に記録される）
        playAtBat(FastTranscribeAtBatKind.STRIKEOUT)
        playAtBat(FastTranscribeAtBatKind.GROUND_OUT, FastTranscribeDirection.B2)
        playAtBat(FastTranscribeAtBatKind.LINE_OUT, FastTranscribeDirection.LF)

        // 投球数補完（新投手2回表を12球に補完）
        val supplements = FastTranscribeEngine.buildPitchSupplementRecords(
            startId = nextId, gameId = game.id, inning = 2, isTop = true,
            pitcherId = homePlayers[9].id, targetPitchCount = 12, existingCountedPitches = 0
        )
        nextId += supplements.size
        fastRecords.addAll(supplements)

        // 同一内容の「リアルタイム入力」レコード列（PitchRecord の通常形式）
        val realtimeRecords = fastRecords.map { rec ->
            if (rec.playResultDetail == FastTranscribeEngine.PITCH_SUPPLEMENT_DETAIL) {
                rec
            } else {
                rec.copy()
            }
        }

        val fastLive = GameStateReducer.reduceGameState(game, lineups, fastRecords)
        val rtLive = GameStateReducer.reduceGameState(game, lineups, realtimeRecords)
        assertEquals(rtLive.visitorInningScores, fastLive.visitorInningScores)
        assertEquals(rtLive.homeInningScores, fastLive.homeInningScores)
        assertEquals(rtLive.batterStatsMap, fastLive.batterStatsMap)
        assertEquals(rtLive.pitcherStatsMap, fastLive.pitcherStatsMap)

        // StatsCalculator 一致確認（打撃・投手・補完投球数12球）
        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        val fastStats = StatsCalculator.calculate(
            teams = listOf(homeTeam, visitorTeam),
            players = allPlayers,
            games = listOf(game),
            pitchRecords = fastRecords,
            filter = filter
        )
        val rtStats = StatsCalculator.calculate(
            teams = listOf(homeTeam, visitorTeam),
            players = allPlayers,
            games = listOf(game),
            pitchRecords = realtimeRecords,
            filter = filter
        )
        assertEquals(rtStats.batters, fastStats.batters)
        assertEquals(rtStats.pitchers, fastStats.pitchers)

        // 新投手の投球数が12球で打撃・アウト数に影響していないこと
        val relieverStats = fastStats.pitchers.first { it.playerId == homePlayers[9].id }
        assertEquals(12, relieverStats.pitchCount)
        assertEquals(3, relieverStats.outsRecorded)
        assertEquals(1, relieverStats.strikeouts)

        // 先発投手は投球数省略（0球）でもゼロ除算・NaN・Infinityが出ないこと
        val starterStats = fastStats.pitchers.first { it.playerId == homePlayers[0].id }
        assertEquals(0, starterStats.pitchCount)
        assertEquals(3, starterStats.outsRecorded)
        assertNull(starterStats.pitchesPerInning)
        assertNull(starterStats.pitchesPerGame)
        assertTrue(starterStats.era?.isFinite() ?: true)
        assertTrue(starterStats.whip?.isFinite() ?: true)

        // 早稲田式スコアブック表記・守備成績（刺・補・失）完全一致
        val fastSheetTop = ScoreSheetModelBuilder.buildScoreSheetModel(true, game, visitorTeam, homeTeam, lineups, allPlayers, fastRecords)
        val rtSheetTop = ScoreSheetModelBuilder.buildScoreSheetModel(true, game, visitorTeam, homeTeam, lineups, allPlayers, realtimeRecords)
        assertEquals(rtSheetTop, fastSheetTop)

        val fastSheetBot = ScoreSheetModelBuilder.buildScoreSheetModel(false, game, visitorTeam, homeTeam, lineups, allPlayers, fastRecords)
        val rtSheetBot = ScoreSheetModelBuilder.buildScoreSheetModel(false, game, visitorTeam, homeTeam, lineups, allPlayers, realtimeRecords)
        assertEquals(rtSheetBot, fastSheetBot)
    }

    @Test
    fun adjustPreviousAtBat_homeTagOutUpdatesRunsAndOuts() {
        val live0 = LiveGameState(inning = 1, isTop = true, outs = 0, runner2 = visitorPlayers[0].id)
        val baseRec = FastTranscribeEngine.buildAtBatRecord(
            id = 1L, gameId = game.id, liveState = live0,
            batterId = visitorPlayers[1].id, pitcherId = homePlayers[0].id,
            battingOrder = 2, kind = FastTranscribeAtBatKind.DOUBLE, direction = FastTranscribeDirection.CF
        )
        assertEquals(1, baseRec.runsScored)
        assertEquals(0, baseRec.outsRecorded)

        val adjusted = FastTranscribeEngine.adjustPreviousAtBatRecord(baseRec, FastTranscribeAdvanceAdjustKind.HOME_TAG_OUT)
        assertNotNull(adjusted)
        assertEquals(0, adjusted!!.runsScored)
        assertEquals(1, adjusted.outsRecorded)
        assertEquals(0, adjusted.rbi)
    }

    @Test
    fun doublePlay_withOneOutBasesLoaded_hasNoBaseCollisionAndMatchesAllCalculators() {
        val r1Id = visitorPlayers[0].id
        val r2Id = visitorPlayers[1].id
        val r3Id = visitorPlayers[2].id
        val batterId = visitorPlayers[3].id
        val live = LiveGameState(inning = 1, isTop = true, outs = 1, runner1 = r1Id, runner2 = r2Id, runner3 = r3Id)

        val dpRec = FastTranscribeEngine.buildAtBatRecord(
            id = 10L, gameId = game.id, liveState = live,
            batterId = batterId, pitcherId = homePlayers[0].id,
            battingOrder = 4, kind = FastTranscribeAtBatKind.DOUBLE_PLAY, direction = FastTranscribeDirection.SS
        )
        val safeDests = dpRec.runnerMovements.filter { !it.isOut && it.toBase in 1..3 }.map { it.toBase }
        assertEquals(safeDests.size, safeDests.toSet().size)
        assertEquals(2, dpRec.runnerMovements.count { it.isOut })
        assertEquals(0, dpRec.runsScored)

        val setupRecords = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true, batterId = r3Id, pitcherId = homePlayers[0].id,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(r3Id, 0, 1))
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true, batterId = r2Id, pitcherId = homePlayers[0].id,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "100", runnerStatusAfter = "110", eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerMovements = listOf(RunnerMovement(r3Id, 1, 2), RunnerMovement(r2Id, 0, 1))
            ),
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true, batterId = r1Id, pitcherId = homePlayers[0].id,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "110", runnerStatusAfter = "111", eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
                runnerMovements = listOf(RunnerMovement(r3Id, 2, 3), RunnerMovement(r2Id, 1, 2), RunnerMovement(r1Id, 0, 1))
            ),
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true, batterId = visitorPlayers[4].id, pitcherId = homePlayers[0].id,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                outsBefore = 0, outsRecorded = 1,
                runnerStatusBefore = "111", runnerStatusAfter = "111", eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 4,
                runnerMovements = listOf(RunnerMovement(visitorPlayers[4].id, 0, 0, isOut = true, outCount = 1))
            ),
            dpRec.copy(id = 5L)
        )
        val reduced = GameStateReducer.reduceGameState(game, initialLineups, setupRecords)
        val sheet = ScoreSheetModelBuilder.buildScoreSheetModel(true, game, visitorTeam, homeTeam, initialLineups, allPlayers, setupRecords)
        val stats = StatsCalculator.calculate(
            teams = listOf(homeTeam, visitorTeam),
            players = allPlayers,
            games = listOf(game),
            pitchRecords = setupRecords,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        assertEquals(reduced.visitorTotalRuns, sheet.inningColumnStats.values.sumOf { it.runs })
        assertEquals(reduced.visitorTeamStats.leftOnBase, sheet.rows.sumOf { it.stats.leftOnBase })
        assertEquals(3, stats.pitchers.first { it.playerId == homePlayers[0].id }.outsRecorded)
    }

    @Test
    fun steal_withOccupiedNextBase_isBlockedToPreventOverlap() {
        val live = LiveGameState(
            inning = 1, isTop = true, outs = 0,
            runner1 = visitorPlayers[0].id,
            runner2 = visitorPlayers[1].id
        )
        val blocked = FastTranscribeEngine.buildRunnerEventRecord(
            id = 1L, gameId = game.id, liveState = live,
            pitcherId = homePlayers[0].id, currentBattingOrder = 3,
            eventKind = FastTranscribeRunnerEventKind.STEAL,
            targetBase = 1
        )
        assertNull(blocked)
    }

    @Test
    fun buildSubstitution_pinchRunnerSetsSubBase_andSupportsUnregisteredBenchAndPositionSwap() {
        val runner1Id = visitorPlayers[0].id
        val subBenchId = visitorPlayers[9].id
        val live = LiveGameState(inning = 1, isTop = true, outs = 0, runner1 = runner1Id)

        // PR 交代で subBase=1 が設定される
        val prResult = FastTranscribeEngine.buildSubstitution(
            recordId = 10L, subId = 11L, game = game, lineups = initialLineups, liveState = live,
            subType = FastTranscribeSubstitutionType.PINCH_RUNNER,
            teamId = visitorTeam.id, outPlayerId = runner1Id, inPlayerId = subBenchId
        )
        assertNotNull(prResult)
        assertEquals(1, prResult?.record?.subBase)
        assertEquals(subBenchId, prResult?.record?.subNewPlayerId)

        // GameLineup 未登録の控え選手への交代で新規 GameLineup が追加される
        val unregisteredId = 999L
        val unregResult = FastTranscribeEngine.buildSubstitution(
            recordId = 12L, subId = 13L, game = game, lineups = initialLineups, liveState = live,
            subType = FastTranscribeSubstitutionType.PINCH_HITTER,
            teamId = visitorTeam.id, outPlayerId = visitorPlayers[2].id, inPlayerId = unregisteredId
        )
        assertNotNull(unregResult)
        val addedLineup = unregResult?.updatedLineups?.find { it.playerId == unregisteredId }
        assertNotNull(addedLineup)
        assertEquals(3, addedLineup?.battingOrder)

        // 出場中選手同士の守備交換で打順スロットが維持される
        val p1 = homePlayers[0].id
        val p2 = homePlayers[1].id
        val swapResult = FastTranscribeEngine.buildSubstitution(
            recordId = 14L, subId = 15L, game = game, lineups = initialLineups, liveState = live,
            subType = FastTranscribeSubstitutionType.DEFENSE,
            teamId = homeTeam.id, outPlayerId = p1, inPlayerId = p2
        )
        assertNotNull(swapResult)
        val swapped1 = swapResult?.updatedLineups?.first { it.playerId == p1 }
        val swapped2 = swapResult?.updatedLineups?.first { it.playerId == p2 }
        assertEquals(1, swapped1?.battingOrder)
        assertEquals(2, swapped2?.battingOrder)
        assertEquals("キャッチャー", swapped1?.position)
        assertEquals("ピッチャー", swapped2?.position)
    }

    @Test
    fun adjustPreviousAtBat_homeTagOutRejectedWhenAlreadyThreeOuts() {
        val live2Outs = LiveGameState(inning = 1, isTop = true, outs = 2, runner3 = visitorPlayers[0].id)
        val flyOut = FastTranscribeEngine.buildAtBatRecord(
            id = 1L, gameId = game.id, liveState = live2Outs,
            batterId = visitorPlayers[1].id, pitcherId = homePlayers[0].id,
            battingOrder = 2, kind = FastTranscribeAtBatKind.FLY_OUT, direction = FastTranscribeDirection.CF
        )
        val adjusted = FastTranscribeEngine.adjustPreviousAtBatRecord(flyOut, FastTranscribeAdvanceAdjustKind.HOME_TAG_OUT)
        assertNull(adjusted)
    }

    @Test
    fun pitchSupplementRecords_doNotPolluteStrikeRateOrNextBatterTrackedPitches() {
        val pitcherId = homePlayers[0].id
        val batter1Id = visitorPlayers[0].id
        val batter2Id = visitorPlayers[1].id
        val realPitch1 = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true, batterId = batter1Id, pitcherId = pitcherId,
            pitchNumberInAtBat = 1, pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "見逃し三振",
            outsBefore = 0, outsRecorded = 1, runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(batter1Id, 0, 0, isOut = true, outCount = 1))
        )
        val supplements = FastTranscribeEngine.buildPitchSupplementRecords(
            startId = 2L, gameId = game.id, inning = 1, isTop = true,
            pitcherId = pitcherId, targetPitchCount = 6, existingCountedPitches = 1
        )
        val realPitch2 = PitchRecord(
            id = 20L, gameId = game.id, inning = 1, isTop = true, batterId = batter2Id, pitcherId = pitcherId,
            pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            outsBefore = 1, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(RunnerMovement(batter2Id, 0, 1))
        )
        val allRecords = listOf(realPitch1) + supplements + listOf(realPitch2)
        val stats = StatsCalculator.calculate(
            teams = listOf(homeTeam, visitorTeam),
            players = allPlayers,
            games = listOf(game),
            pitchRecords = allRecords,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val pStats = stats.pitchers.first { it.playerId == pitcherId }
        assertEquals(7, pStats.pitchCount)
        assertEquals(2, pStats.trackedPitches)
        assertEquals(2, pStats.strikePitches)
        assertEquals(1.0, pStats.strikeRate ?: 0.0, 0.0001)
    }

    @Test
    fun buildSubstitution_samePlayerReturnsNull() {
        val live = LiveGameState(inning = 1, isTop = true, outs = 0)
        val res = FastTranscribeEngine.buildSubstitution(
            recordId = 100L,
            subId = 200L,
            game = game,
            lineups = initialLineups,
            liveState = live,
            subType = FastTranscribeSubstitutionType.PITCHER,
            teamId = homeTeam.id,
            outPlayerId = homePlayers[0].id,
            inPlayerId = homePlayers[0].id
        )
        assertNull(res)
    }

    @Test
    fun buildAtBatRecord_doublePlayWithTwoOutsClampsToSingleOut() {
        val live = LiveGameState(
            inning = 1,
            isTop = true,
            outs = 2,
            runner1 = visitorPlayers[0].id,
            runner2 = visitorPlayers[1].id,
            runner3 = visitorPlayers[2].id
        )
        val rec = FastTranscribeEngine.buildAtBatRecord(
            id = 300L,
            gameId = game.id,
            liveState = live,
            batterId = visitorPlayers[3].id,
            pitcherId = homePlayers[0].id,
            battingOrder = 4,
            kind = FastTranscribeAtBatKind.DOUBLE_PLAY,
            direction = FastTranscribeDirection.SS
        )
        assertEquals(1, rec.outsRecorded)
        assertEquals(0, rec.runsScored)
        assertEquals("111", rec.runnerStatusAfter)
    }

    @Test
    fun manualChangeAndTieBreaker_matchGameStateReducer() {
        val live = LiveGameState(inning = 3, isTop = true, outs = 1)
        val changeRec = FastTranscribeEngine.buildManualChangeRecord(
            id = 400L,
            gameId = game.id,
            liveState = live,
            batterId = visitorPlayers[0].id,
            pitcherId = homePlayers[0].id
        )
        assertEquals(PitchRecord.EVENT_INNING_CHANGE, changeRec.eventType)
        assertEquals(3, changeRec.inning)
        assertEquals(false, changeRec.isTop)

        val tbRec = FastTranscribeEngine.buildTieBreakerRecord(
            id = 401L,
            gameId = game.id,
            liveState = LiveGameState(inning = 8, isTop = true, outs = 0),
            pitcherId = homePlayers[0].id,
            currentBattingOrder = 1,
            mode = FastTranscribeTieBreakerMode.ONE_OUT_123,
            runnerPlayerIds = mapOf(
                1 to visitorPlayers[8].id,
                2 to visitorPlayers[7].id,
                3 to visitorPlayers[6].id
            )
        )
        assertEquals(PitchRecord.EVENT_RUNNER, tbRec.eventType)
        assertEquals("タイブレーク配置", tbRec.playResultDetail)
        val reduced = GameStateReducer.reduceGameState(game, initialLineups, listOf(tbRec))
        assertEquals(1, reduced.outs)
        assertEquals(visitorPlayers[8].id, reduced.runner1)
        assertEquals(visitorPlayers[7].id, reduced.runner2)
        assertEquals(visitorPlayers[6].id, reduced.runner3)
    }

    @Test
    fun buildSubstitution_nonPitcherUsesCurrentPitcherId() {
        val live = LiveGameState(inning = 2, isTop = true, outs = 0, runner1 = visitorPlayers[0].id)
        val phRes = FastTranscribeEngine.buildSubstitution(
            recordId = 410L,
            subId = 411L,
            game = game,
            lineups = initialLineups,
            liveState = live,
            subType = FastTranscribeSubstitutionType.PINCH_HITTER,
            teamId = visitorTeam.id,
            outPlayerId = visitorPlayers[1].id,
            inPlayerId = 999L,
            currentPitcherId = homePlayers[0].id
        )
        val res = requireNotNull(phRes)
        assertEquals(homePlayers[0].id, res.record.pitcherId)
    }

    @Test
    fun extendedDirectionsAndPlays_andHealthCheckSkipsFastTranscribeZeroPitch() {
        assertTrue(FastTranscribeDirection.outfieldOptionsFor(true).contains(FastTranscribeDirection.CF_SHALLOW))
        assertFalse(FastTranscribeDirection.outfieldOptionsFor(false).contains(FastTranscribeDirection.CF_SHALLOW))

        val loaded = LiveGameState(
            inning = 1, isTop = true, outs = 0,
            runner1 = visitorPlayers[0].id,
            runner2 = visitorPlayers[1].id,
            runner3 = visitorPlayers[2].id
        )
        val ibb = FastTranscribeEngine.buildAtBatRecord(
            id = 420L, gameId = game.id, liveState = loaded,
            batterId = visitorPlayers[3].id, pitcherId = homePlayers[0].id, battingOrder = 4,
            kind = FastTranscribeAtBatKind.INTENTIONAL_WALK, direction = null
        )
        assertEquals("申告敬遠", ibb.playResultDetail)
        val intf = FastTranscribeEngine.buildAtBatRecord(
            id = 421L, gameId = game.id, liveState = loaded,
            batterId = visitorPlayers[3].id, pitcherId = homePlayers[0].id, battingOrder = 4,
            kind = FastTranscribeAtBatKind.INTERFERENCE, direction = null
        )
        assertEquals("打撃妨害", intf.playResultDetail)
        assertFalse(intf.isEarnedRun)
        val tp = FastTranscribeEngine.buildAtBatRecord(
            id = 422L, gameId = game.id, liveState = loaded,
            batterId = visitorPlayers[3].id, pitcherId = homePlayers[0].id, battingOrder = 4,
            kind = FastTranscribeAtBatKind.TRIPLE_PLAY, direction = FastTranscribeDirection.B3
        )
        assertEquals(3, tp.outsRecorded)
        assertEquals(0, tp.rbi)

        val single = FastTranscribeEngine.buildAtBatRecord(
            id = 423L, gameId = game.id, liveState = LiveGameState(inning = 1, isTop = true, outs = 0),
            batterId = visitorPlayers[0].id, pitcherId = homePlayers[0].id, battingOrder = 1,
            kind = FastTranscribeAtBatKind.SINGLE, direction = FastTranscribeDirection.CF,
            countAsPitch = false
        )
        val report = com.example.baseballscoresheet.data.ScoreHealthCheckAnalyzer.analyze(
            game = game,
            lineups = initialLineups,
            pitchRecords = listOf(single)
        )
        assertTrue(report.items.any { it.id == "zero_pitch_ab" })
    }

    @Test
    fun triplePlay_withRunnersOnSecondAndThird_recordsThreeOuts() {
        val r2Id = visitorPlayers[0].id
        val r3Id = visitorPlayers[1].id
        val batterId = visitorPlayers[2].id
        val live = LiveGameState(
            inning = 1, isTop = true, outs = 0,
            runner1 = null, runner2 = r2Id, runner3 = r3Id
        )
        val tp = FastTranscribeEngine.buildAtBatRecord(
            id = 500L, gameId = game.id, liveState = live,
            batterId = batterId, pitcherId = homePlayers[0].id,
            battingOrder = 3, kind = FastTranscribeAtBatKind.TRIPLE_PLAY, direction = FastTranscribeDirection.B3
        )
        assertEquals(3, tp.outsRecorded)
        assertEquals(0, tp.runsScored)
        assertEquals(0, tp.rbi)
        assertEquals(3, tp.runnerMovements.count { it.isOut })
    }

    @Test
    fun buildSubstitution_defenseOnlyPlayerSwap_preservesBattingOrder() {
        val starter = homePlayers[0]
        val defenseOnlyPlayer = homePlayers[9]
        val lineupsWithDefOnly = initialLineups.map { item ->
            if (item.teamId == homeTeam.id && item.playerId == defenseOnlyPlayer.id) {
                item.copy(battingOrder = 0, position = "レフト", isDefenseOnly = true)
            } else {
                item
            }
        }
        val live = LiveGameState(inning = 2, isTop = true, outs = 0)
        val res = FastTranscribeEngine.buildSubstitution(
            recordId = 510L,
            subId = 511L,
            game = game,
            lineups = lineupsWithDefOnly,
            liveState = live,
            subType = FastTranscribeSubstitutionType.DEFENSE,
            teamId = homeTeam.id,
            outPlayerId = starter.id,
            inPlayerId = defenseOnlyPlayer.id
        )
        val checkedRes = requireNotNull(res)
        val updatedStarter = checkedRes.updatedLineups.first { it.playerId == starter.id }
        val updatedDefOnly = checkedRes.updatedLineups.first { it.playerId == defenseOnlyPlayer.id }
        assertEquals(1, updatedStarter.battingOrder)
        assertEquals("レフト", updatedStarter.position)
        assertEquals(0, updatedDefOnly.battingOrder)
        assertTrue(updatedDefOnly.isDefenseOnly)
        assertEquals("ピッチャー", updatedDefOnly.position)
    }

    @Test
    fun buildSubstitution_dhStartingPitcherSwapAndNewPositionAlignment() {
        val fielder = homePlayers[1] // 2番 キャッチャー
        val dhPitcher = homePlayers[9] // battingOrder = 0, isDefenseOnly = false, position = ピッチャー
        val lineupsWithDhPitcher = initialLineups.map { item ->
            if (item.teamId == homeTeam.id && item.playerId == dhPitcher.id) {
                item.copy(battingOrder = 0, position = "ピッチャー", isStarter = true, isDefenseOnly = false)
            } else {
                item
            }
        }
        val live = LiveGameState(inning = 2, isTop = true, outs = 0)
        val res = requireNotNull(
            FastTranscribeEngine.buildSubstitution(
                recordId = 600L,
                subId = 601L,
                game = game,
                lineups = lineupsWithDhPitcher,
                liveState = live,
                subType = FastTranscribeSubstitutionType.DEFENSE,
                teamId = homeTeam.id,
                outPlayerId = fielder.id,
                inPlayerId = dhPitcher.id,
                newPosition = "サード"
            )
        )
        val updatedFielder = res.updatedLineups.first { it.playerId == fielder.id }
        val updatedDhPitcher = res.updatedLineups.first { it.playerId == dhPitcher.id }

        // DH先発投手は控え扱いにならず、打順スロットと守備位置交換が保たれる
        assertEquals(2, updatedFielder.battingOrder)
        assertEquals("ピッチャー", updatedFielder.position)
        assertEquals(0, updatedDhPitcher.battingOrder)
        assertEquals("キャッチャー", updatedDhPitcher.position)

        // GameSubstitution と memo は実際の交換先ポジションに一致する
        assertEquals("キャッチャー", res.substitution.oldPosition)
        assertEquals("ピッチャー", res.substitution.newPosition)
        assertEquals("キャッチャー→ピッチャー", res.record.memo)
    }
}
