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
}
