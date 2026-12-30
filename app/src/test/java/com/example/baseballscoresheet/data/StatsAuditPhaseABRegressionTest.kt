package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import com.example.baseballscoresheet.ui.score.BatterGameStats
import com.example.baseballscoresheet.ui.score.GameStateReducer
import com.example.baseballscoresheet.ui.score.QuickBatterStats
import com.example.baseballscoresheet.ui.score.ScoreStatsUtils
import com.example.baseballscoresheet.ui.stats.TeamStatsViewModel
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 成績・集計監査フェーズA/B修正の網羅回帰テスト。
 */
class StatsAuditPhaseABRegressionTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private val myTeam = Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)
    private val oppTeam = Team(id = 2L, name = "相手チーム", abbreviation = "相", isMyTeam = false)

    private fun player(
        id: Long,
        teamId: Long = myTeam.id,
        name: String = "選手$id",
        number: Int = id.toInt(),
        isTemporary: Boolean = false,
        isActive: Boolean = true
    ) = Player(
        id = id,
        teamId = teamId,
        name = name,
        kana = "",
        defaultUniformNumber = number,
        throwBat = "右投右打",
        isTemporary = isTemporary,
        isActive = isActive
    )

    private fun game(
        id: Long,
        date: String,
        homeTeamId: Long = myTeam.id,
        visitorTeamId: Long = oppTeam.id,
        isFinished: Boolean = true,
        isTeeBall: Boolean = false,
        manualStats: ManualGameStats? = null
    ) = Game(
        id = id,
        date = date,
        homeTeamId = homeTeamId,
        visitorTeamId = visitorTeamId,
        location = "市民球場",
        memo = "",
        isFinished = isFinished,
        isTeeBall = isTeeBall,
        manualStats = manualStats
    )

    private fun rec(
        id: Long,
        gameId: Long,
        inning: Int = 1,
        isTop: Boolean = true,
        batterId: Long,
        pitcherId: Long,
        pitchNumberInAtBat: Int = 1,
        pitchResult: String,
        playResultType: String? = null,
        playResultDetail: String? = null,
        fielderInvolved: Int? = null,
        errorFielder: Int? = null,
        playSequence: String? = null,
        runnerOutSequence: String? = null,
        outsBefore: Int = 0,
        outsRecorded: Int? = null,
        rbi: Int = 0,
        runsScored: Int = 0,
        isEarnedRun: Boolean = true,
        runnerStatusBefore: String = "000",
        runnerStatusAfter: String = "000",
        eventType: String? = PitchRecord.EVENT_AT_BAT,
        battingOrder: Int? = null,
        subBase: Int? = null,
        subNewPlayerId: Long? = null,
        isPitchCounted: Boolean = true,
        runnerMovements: List<RunnerMovement> = emptyList()
    ) = PitchRecord(
        id = id,
        gameId = gameId,
        inning = inning,
        isTop = isTop,
        batterId = batterId,
        pitcherId = pitcherId,
        pitchNumberInAtBat = pitchNumberInAtBat,
        pitchResult = pitchResult,
        playResultType = playResultType,
        playResultDetail = playResultDetail,
        fielderInvolved = fielderInvolved,
        errorFielder = errorFielder,
        playSequence = playSequence,
        runnerOutSequence = runnerOutSequence,
        outsBefore = outsBefore,
        outsRecorded = outsRecorded,
        rbi = rbi,
        runsScored = runsScored,
        isEarnedRun = isEarnedRun,
        runnerStatusBefore = runnerStatusBefore,
        runnerStatusAfter = runnerStatusAfter,
        eventType = eventType,
        battingOrder = battingOrder,
        subBase = subBase,
        subNewPlayerId = subNewPlayerId,
        isPitchCounted = isPitchCounted,
        runnerMovements = runnerMovements
    )

    private fun calendarOf(year: Int, month1Based: Int, day: Int): Calendar =
        Calendar.getInstance().apply {
            set(year, month1Based - 1, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

    // 1. 過去プレー編集時のRBI再計算（単打→エラー/併殺/振り逃げ→0、ゴロ→本塁打→1等）
    @Test
    fun pastPlayEdit_recalculatesRbi_forErrorDpDroppedThirdStrikeAndHomeRun() {
        val rbiSingle = rec(
            id = 10L, gameId = 1L, batterId = 101L, pitcherId = 201L,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 8, outsBefore = 0, rbi = 1, runsScored = 1, isEarnedRun = true,
            runnerStatusBefore = "001", runnerStatusAfter = "100", battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(100L, fromBase = 3, toBase = 4, isOut = false, scoredByError = false),
                RunnerMovement(101L, fromBase = 0, toBase = 1, isOut = false)
            )
        )

        val toError = PitchRecordEditHelper.applyPlayResultEdit(
            record = rbiSingle, newDetail = "エラー", fielderInvolved = 6,
            rbi = rbiSingle.rbi, runsScored = rbiSingle.runsScored, isEarnedRun = false,
            batterId = rbiSingle.batterId, pitcherId = rbiSingle.pitcherId
        )
        assertEquals(0, toError.rbi)

        val toDp = PitchRecordEditHelper.applyPlayResultEdit(
            record = rbiSingle, newDetail = "併殺打", fielderInvolved = 6,
            rbi = rbiSingle.rbi, runsScored = rbiSingle.runsScored, isEarnedRun = true,
            batterId = rbiSingle.batterId, pitcherId = rbiSingle.pitcherId
        )
        assertEquals(0, toDp.rbi)

        val toDroppedThirdStrike = PitchRecordEditHelper.applyPlayResultEdit(
            record = rbiSingle, newDetail = "振り逃げ(セーフ)", fielderInvolved = 2,
            rbi = rbiSingle.rbi, runsScored = rbiSingle.runsScored, isEarnedRun = false,
            batterId = rbiSingle.batterId, pitcherId = rbiSingle.pitcherId
        )
        assertEquals(0, toDroppedThirdStrike.rbi)

        val groundOut = rec(
            id = 11L, gameId = 1L, batterId = 102L, pitcherId = 201L,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
            fielderInvolved = 6, outsBefore = 1, rbi = 0, runsScored = 0, isEarnedRun = true,
            battingOrder = 3,
            runnerMovements = listOf(RunnerMovement(102L, fromBase = 0, toBase = 0, isOut = true, outCount = 2))
        )
        val toHomeRun = PitchRecordEditHelper.applyPlayResultEdit(
            record = groundOut, newDetail = "本塁打", fielderInvolved = 7,
            rbi = 0, runsScored = 0, isEarnedRun = true,
            batterId = groundOut.batterId, pitcherId = groundOut.pitcherId
        )
        assertEquals(1, toHomeRun.runsScored)
        assertEquals(1, toHomeRun.rbi)
    }

    // 2. 仮メンバー登板時の outsInHalf / 非自責追跡 & teamBatting/teamPitching と record.runsScored/Allowed 一致
    @Test
    fun temporaryPlayerPitching_tracksOutsInHalfUnearnedAndTeamTotalsMatchRecord() {
        val regPitcher = player(101L, name = "登録投手", number = 1)
        val tempPitcher = player(102L, name = "仮投手", number = 99, isTemporary = true)
        val tempBatter = player(103L, name = "仮打者", number = 98, isTemporary = true)
        val opp1 = player(201L, teamId = oppTeam.id, name = "相手1", number = 1)
        val opp2 = player(202L, teamId = oppTeam.id, name = "相手2", number = 2)
        val opp3 = player(203L, teamId = oppTeam.id, name = "相手3", number = 3)
        val opp4 = player(204L, teamId = oppTeam.id, name = "相手4", number = 4)

        val g = game(id = 50L, date = "2026-06-10")
        val records = listOf(
            // 1回表（自チーム守備）：仮投手が2アウト奪取後にエラー出塁を許す -> 2アウト+エラー=本来チェンジ状態
            rec(
                id = 1L, gameId = g.id, inning = 1, isTop = true,
                batterId = opp1.id, pitcherId = tempPitcher.id,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
                outsBefore = 0, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(opp1.id, 0, 0, isOut = true, outCount = 1))
            ),
            rec(
                id = 2L, gameId = g.id, inning = 1, isTop = true,
                batterId = opp2.id, pitcherId = tempPitcher.id,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                outsBefore = 1, battingOrder = 2,
                runnerMovements = listOf(RunnerMovement(opp2.id, 0, 0, isOut = true, outCount = 2))
            ),
            rec(
                id = 3L, gameId = g.id, inning = 1, isTop = true,
                batterId = opp3.id, pitcherId = tempPitcher.id,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
                errorFielder = 6, outsBefore = 2, runnerStatusAfter = "100", battingOrder = 3,
                runnerMovements = listOf(RunnerMovement(opp3.id, 0, 1, isOut = false, cause = "E"))
            ),
            // 登録投手へ継投し2ラン本塁打を浴びる（エラー出塁のopp3の1点は非自責、opp4自身の1点は自責 -> earnedRuns=1）
            rec(
                id = 4L, gameId = g.id, inning = 1, isTop = true,
                batterId = opp4.id, pitcherId = regPitcher.id,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
                outsBefore = 2, runsScored = 2, rbi = 2, isEarnedRun = true,
                runnerStatusBefore = "100", runnerStatusAfter = "000", battingOrder = 4,
                runnerMovements = listOf(
                    RunnerMovement(opp3.id, 1, 4, isOut = false),
                    RunnerMovement(opp4.id, 0, 4, isOut = false)
                )
            ),
            // 登録投手が2アウト分の併殺打を取っても、仮投手が既に2アウト奪取済みのため outsInHalf クランプで1アウトのみ加算
            rec(
                id = 5L, gameId = g.id, inning = 1, isTop = true,
                batterId = opp1.id, pitcherId = regPitcher.id,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "併殺打",
                outsBefore = 2, outsRecorded = 2, battingOrder = 5,
                runnerMovements = listOf(
                    RunnerMovement(opp2.id, 1, 0, isOut = true, outCount = 3),
                    RunnerMovement(opp1.id, 0, 0, isOut = true, outCount = 3)
                )
            ),
            // 1回裏（自チーム攻撃）：仮打者がソロ本塁打
            rec(
                id = 6L, gameId = g.id, inning = 1, isTop = false,
                batterId = tempBatter.id, pitcherId = opp1.id,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
                outsBefore = 0, runsScored = 1, rbi = 1, isEarnedRun = true, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(tempBatter.id, 0, 4, isOut = false))
            )
        )

        val snapshot = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(regPitcher, tempPitcher, tempBatter, opp1, opp2, opp3, opp4),
            games = listOf(g),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL),
            referenceDate = calendarOf(2026, 6, 15)
        )

        assertTrue(snapshot.pitchers.none { it.playerId == tempPitcher.id })
        assertTrue(snapshot.batters.none { it.playerId == tempBatter.id })

        val regPitcherStats = snapshot.pitchers.firstOrNull { it.playerId == regPitcher.id }
        assertNotNull(regPitcherStats)
        assertEquals(1, regPitcherStats?.runsAllowed) // opp3 は前投手(tempPitcher)責任、regPitcher には打者 opp4 の1失点のみ帰属
        assertEquals(0, regPitcherStats?.earnedRuns)  // 2死エラー延命後の本塁打のため公認野球規則9.16(a)により非自責
        assertEquals(1, regPitcherStats?.outsRecorded) // 仮投手の2アウトが outsInHalf に反映され 3-2=1 にクランプ

        assertEquals(1, snapshot.record.runsScored)
        assertEquals(2, snapshot.record.runsAllowed)
        assertEquals(snapshot.record.runsScored, snapshot.teamBatting.runs)
        assertEquals(snapshot.record.runsAllowed, snapshot.teamPitching.runsAllowed)
        assertEquals(3, snapshot.teamPitching.outsRecorded) // 仮投手2 + 登録投手1 = 3アウト
    }

    // 3. スコア＋手動混在時の投手 K-BB% 正常化 & teamPitching.trackedBattersFaced 非0
    @Test
    fun mixedScoreAndManualPitching_normalizesKMinusBbAndSetsTeamTrackedBf() {
        val ace = player(101L, name = "エース", number = 1)
        val opp1 = player(201L, teamId = oppTeam.id, name = "相手1", number = 1)
        val opp2 = player(202L, teamId = oppTeam.id, name = "相手2", number = 2)
        val opp3 = player(203L, teamId = oppTeam.id, name = "相手3", number = 3)

        val scoreGame = game(id = 60L, date = "2026-06-01")
        val scoreRecords = listOf(
            rec(
                id = 1L, gameId = scoreGame.id, inning = 1, isTop = true,
                batterId = opp1.id, pitcherId = ace.id,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
                outsBefore = 0, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(opp1.id, 0, 0, isOut = true, outCount = 1))
            ),
            rec(
                id = 2L, gameId = scoreGame.id, inning = 1, isTop = true,
                batterId = opp2.id, pitcherId = ace.id,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "見逃し三振",
                outsBefore = 1, battingOrder = 2,
                runnerMovements = listOf(RunnerMovement(opp2.id, 0, 0, isOut = true, outCount = 2))
            ),
            rec(
                id = 3L, gameId = scoreGame.id, inning = 1, isTop = true,
                batterId = opp3.id, pitcherId = ace.id,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
                outsBefore = 2, battingOrder = 3,
                runnerMovements = listOf(RunnerMovement(opp3.id, 0, 0, isOut = true, outCount = 3))
            )
        )

        val manualGame = game(
            id = 61L,
            date = "2026-06-05",
            manualStats = ManualGameStats(
                myTeamScore = 4,
                opponentScore = 1,
                gameCountOverride = 1,
                pitcherLines = listOf(
                    ManualPitcherLine(
                        playerId = ace.id,
                        outsRecorded = 6,
                        pitchCount = 35,
                        hitsAllowed = 2,
                        runsAllowed = 1,
                        earnedRuns = 1,
                        strikeouts = 5,
                        walks = 1,
                        hbp = 0
                    )
                )
            )
        )

        val snapshot = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(ace, opp1, opp2, opp3),
            games = listOf(scoreGame, manualGame),
            pitchRecords = scoreRecords,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL),
            referenceDate = calendarOf(2026, 6, 15)
        )

        val aceStats = snapshot.pitchers.firstOrNull { it.playerId == ace.id }
        assertNotNull(aceStats)
        assertEquals(12, aceStats?.battersFaced)
        assertEquals(3, aceStats?.trackedBattersFaced)
        val kMinusBb = aceStats?.kMinusBbPct
        assertNotNull(kMinusBb)
        assertEquals(7.0 / 12.0, kMinusBb ?: -1.0, 0.0001)
        assertTrue((kMinusBb ?: 2.0) <= 1.0)
        assertEquals(3, snapshot.teamPitching.trackedBattersFaced)
    }

    // 4. 代走生還の打順別得点反映 & 10番打者以降の打順別集計
    @Test
    fun pinchRunnerRunAndTenthBatter_reflectedInBattingOrderStats() {
        val myBatters = (1..10).map { i -> player(100L + i, name = "打者$i", number = i) }
        val pinchRunner = player(199L, name = "代走", number = 50)
        val oppPitcher = player(201L, teamId = oppTeam.id, name = "相手投手", number = 1)

        val g = game(
            id = 70L, date = "2026-06-12",
            homeTeamId = oppTeam.id, visitorTeamId = myTeam.id,
            isTeeBall = true
        )

        val records = listOf(
            rec(
                id = 1L, gameId = g.id, inning = 1, isTop = true,
                batterId = myBatters[0].id, pitcherId = oppPitcher.id,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                outsBefore = 0, runnerStatusAfter = "100", battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(myBatters[0].id, 0, 1, isOut = false))
            ),
            rec(
                id = 2L, gameId = g.id, inning = 1, isTop = true,
                batterId = myBatters[0].id, pitcherId = oppPitcher.id, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultDetail = "代走",
                eventType = PitchRecord.EVENT_SUBSTITUTION, battingOrder = 1,
                subBase = 1, subNewPlayerId = pinchRunner.id, isPitchCounted = false
            ),
            rec(
                id = 3L, gameId = g.id, inning = 1, isTop = true,
                batterId = myBatters[1].id, pitcherId = oppPitcher.id,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
                outsBefore = 0, runsScored = 2, rbi = 2,
                runnerStatusBefore = "100", runnerStatusAfter = "000", battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(pinchRunner.id, 1, 4, isOut = false),
                    RunnerMovement(myBatters[1].id, 0, 4, isOut = false)
                )
            ),
            rec(
                id = 4L, gameId = g.id, inning = 2, isTop = true,
                batterId = myBatters[9].id, pitcherId = oppPitcher.id,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                outsBefore = 0, runnerStatusAfter = "100", battingOrder = 10,
                runnerMovements = listOf(RunnerMovement(myBatters[9].id, 0, 1, isOut = false))
            )
        )

        val snapshot = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = myBatters + pinchRunner + oppPitcher,
            games = listOf(g),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL),
            referenceDate = calendarOf(2026, 6, 15)
        )

        val order1 = snapshot.battingOrderStats.firstOrNull { it.battingOrder == 1 }
        val order10 = snapshot.battingOrderStats.firstOrNull { it.battingOrder == 10 }
        assertNotNull(order1)
        assertEquals(1, order1?.runs)
        assertNotNull(order10)
        assertEquals(1, order10?.pa)
        assertEquals(1, order10?.hits)
    }

    // 5. 手動記録 recentGames 反映 & 個人CSV(gameCountOverride=0) の last7DaysPitches 反映
    @Test
    fun manualRecentGamesAndSoloPitchingCsvLast7DaysPitches() {
        val batter = player(101L, name = "手動打者", number = 7)
        val pitcher = player(102L, name = "CSV投手", number = 18)

        val manualFullGame = game(
            id = 80L,
            date = "2026-06-12",
            manualStats = ManualGameStats(
                myTeamScore = 5,
                opponentScore = 2,
                gameCountOverride = 1,
                batterLines = listOf(
                    ManualBatterLine(
                        playerId = batter.id,
                        pa = 3,
                        singles = 2,
                        rbi = 1
                    )
                )
            )
        )

        val soloPitchingCsvGame = game(
            id = 81L,
            date = "2026-06-13",
            manualStats = ManualGameStats(
                myTeamScore = 0,
                opponentScore = 0,
                gameCountOverride = 0,
                pitcherLines = listOf(
                    ManualPitcherLine(
                        playerId = pitcher.id,
                        outsRecorded = 9,
                        pitchCount = 45,
                        hitsAllowed = 2,
                        runsAllowed = 1,
                        earnedRuns = 1,
                        strikeouts = 4
                    )
                )
            )
        )

        val snapshot = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter, pitcher),
            games = listOf(manualFullGame, soloPitchingCsvGame),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL),
            referenceDate = calendarOf(2026, 6, 15)
        )

        assertEquals(1, snapshot.record.games)

        val batterStats = snapshot.batters.firstOrNull { it.playerId == batter.id }
        assertNotNull(batterStats)
        assertEquals(1, batterStats?.recentGames?.size)
        assertEquals(2, batterStats?.recentGames?.firstOrNull()?.hits)
        assertEquals(3, batterStats?.recentGames?.firstOrNull()?.ab)

        val pitcherStats = snapshot.pitchers.firstOrNull { it.playerId == pitcher.id }
        assertNotNull(pitcherStats)
        assertEquals(45, pitcherStats?.last7DaysPitches)
        assertEquals("2026-06-13", pitcherStats?.lastAppearanceDate)
    }

    // 6. winsOverride 付き手動試合のスコア編集で勝敗更新
    @Test
    fun manualGameWithWinsOverride_editingScoreClearsOverridesAndUpdatesRecord() = runBlocking {
        val repo = DefaultDataRepository(
            baseDir = tempFolder.newFolder("phase_ab_wins_override"),
            migrationStore = InMemoryPracticeMigrationStore(version = 4)
        )
        repo.awaitInitialized()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val vm = TeamStatsViewModel(repo, scope)
        try {
            vm.uiState.first { it.snapshot.myTeam != null }
            val myTeamId = vm.uiState.value.snapshot.myTeam?.id ?: error("myTeam missing")
            val opp = Team(id = 777L, name = "相手オーバーライド", abbreviation = "相", isMyTeam = false)
            repo.insertTeam(opp)

            val initialGame = game(
                id = 9001L,
                date = "2026-06-10",
                homeTeamId = myTeamId,
                visitorTeamId = opp.id,
                manualStats = ManualGameStats(
                    myTeamScore = 5,
                    opponentScore = 1,
                    gameCountOverride = 1,
                    winsOverride = 1,
                    lossesOverride = 0,
                    drawsOverride = 0
                )
            )
            repo.insertGame(initialGame)

            val saved = vm.saveManualGame(
                date = "2026-06-10",
                opponentTeamId = opp.id,
                newOpponentName = "",
                myTeamScore = 2,
                opponentScore = 5,
                gameType = StatsGameTypeFilter.REGULAR,
                memo = "スコア修正",
                batterLines = emptyList(),
                pitcherLines = emptyList(),
                editGameId = initialGame.id
            )
            assertTrue(saved)

            val updatedGame = repo.games.first().firstOrNull { it.id == initialGame.id }
            assertNotNull(updatedGame)
            val ms = updatedGame?.manualStats
            assertNotNull(ms)
            assertNull(ms?.winsOverride)
            assertNull(ms?.lossesOverride)
            assertNull(ms?.drawsOverride)
            assertEquals(2, ms?.myTeamScore)
            assertEquals(5, ms?.opponentScore)

            vm.setPeriod(StatsPeriodFilter.ALL)
            val state = vm.uiState.first { it.snapshot.record.losses == 1 && it.snapshot.record.wins == 0 }
            assertEquals(0, state.snapshot.record.wins)
            assertEquals(1, state.snapshot.record.losses)
        } finally {
            scope.cancel()
        }
    }

    // 7. CSV取込（エラー行除外の matchedCount、背番号重複時の現役優先、片側 null 自責点合算、自責点>失点エラー）
    @Test
    fun csvImport_errorExclusionActivePriorityEarnedRunsAndValidation() = runBlocking {
        val retiredPlayer = player(301L, name = "卒団 太郎", number = 10, isActive = false)
        val activePlayer = player(302L, name = "現役 次郎", number = 10, isActive = true)

        val csv = """
            日付,対戦相手,背番号,投球回,投球数,被安打,失点,自責点,奪三振
            2026-06-10,相手X,10,2.0,30,1,2,1,3
            2026-06-10,相手X,10,1.0,20,2,1,3,1
        """.trimIndent()
        val parsed = CsvStatsImporter.parse(csv, CsvImportMode.PITCHING, listOf(retiredPlayer, activePlayer))
        assertEquals(2, parsed.totalCount)
        assertEquals(1, parsed.matchedCount)
        assertEquals(activePlayer.id, parsed.pitcherRows[0].matchedPlayer?.id)
        assertNull(parsed.pitcherRows[0].errorReason)
        assertNotNull(parsed.pitcherRows[1].errorReason)

        val repo = DefaultDataRepository(
            baseDir = tempFolder.newFolder("phase_ab_csv_er"),
            migrationStore = InMemoryPracticeMigrationStore(version = 4)
        )
        repo.awaitInitialized()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val vm = TeamStatsViewModel(repo, scope)
        try {
            vm.uiState.first { it.snapshot.myTeam != null }
            val myTeamId = vm.uiState.value.snapshot.myTeam?.id ?: error("myTeam missing")
            val pitcher = player(310L, teamId = myTeamId, name = "合算 投手", number = 21, isActive = true)
            repo.insertPlayer(pitcher)
            vm.uiState.first { s -> s.myPlayers.any { it.id == pitcher.id } }

            val dupCsv = """
                日付,対戦相手,背番号,投球回,投球数,被安打,失点,自責点,奪三振
                2026-06-11,合算相手,21,2.0,30,1,3,,2
                2026-06-11,合算相手,21,1.0,15,1,2,1,1
            """.trimIndent()
            val dupParsed = CsvStatsImporter.parse(dupCsv, CsvImportMode.PITCHING, listOf(pitcher))
            assertEquals(2, dupParsed.matchedCount)
            vm.saveImportedCsvGames("2026-06-11", "合算相手", "", dupParsed)

            val savedGame = repo.games.first().firstOrNull { it.date == "2026-06-11" }
            val line = savedGame?.manualStats?.pitcherLines?.firstOrNull { it.playerId == pitcher.id }
            assertNotNull(line)
            assertEquals(5, line?.runsAllowed)
            assertEquals(4, line?.earnedRuns) // 片側 null 時は既知の自責点 + null側の失点で保持 (3 + 1 = 4)
        } finally {
            scope.cancel()
        }
    }

    // 8. 守備PO/A（4人DP 8-6-4-3 でPO=2、挟殺の同一野手補殺1回制限、振り逃げ無経路）
    @Test
    fun fieldingStats_fourPlayerDpRundownAssistCapAndDroppedThirdStrike() {
        val positions = listOf(
            "ピッチャー", "キャッチャー", "ファースト", "セカンド",
            "サード", "ショート", "レフト", "センター", "ライト"
        )
        val hPlayers = (1..9).map { i -> player(100L + i, teamId = myTeam.id, name = "守備$i", number = i) }
        val vPlayers = (1..9).map { i -> player(200L + i, teamId = oppTeam.id, name = "攻撃$i", number = i) }
        val g = game(id = 90L, date = "2026-06-14")
        val lineups = hPlayers.mapIndexed { i, p ->
            GameLineup(g.id, p.id, myTeam.id, i + 1, positions[i], isStarter = true)
        } + vPlayers.mapIndexed { i, p ->
            GameLineup(g.id, p.id, oppTeam.id, i + 1, positions[i], isStarter = true)
        }

        // (a) 4人DP 8-6-4-3
        val dpRecords = listOf(
            rec(
                id = 1L, gameId = g.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusAfter = "100", battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1, isOut = false))
            ),
            rec(
                id = 2L, gameId = g.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = hPlayers[0].id,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "併殺打",
                playSequence = "8-6-4-3", outsBefore = 0, runnerStatusBefore = "100", runnerStatusAfter = "000",
                battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 1, 0, isOut = true, outCount = 1),
                    RunnerMovement(vPlayers[1].id, 0, 0, isOut = true, outCount = 2)
                )
            )
        )
        val dpRows = GameStateReducer.buildScoreSheetModel(
            isTop = false, game = g, visitorTeam = oppTeam, homeTeam = myTeam,
            lineups = lineups, allPlayers = hPlayers + vPlayers, pitchRecords = dpRecords
        ).rows
        assertEquals(2, dpRows.sumOf { it.putOuts })
        assertEquals(1, dpRows[7].assists)
        assertEquals(0, dpRows[7].putOuts)
        assertEquals(1, dpRows[5].assists)
        assertEquals(0, dpRows[5].putOuts)
        assertEquals(1, dpRows[3].assists)
        assertEquals(1, dpRows[3].putOuts)
        assertEquals(0, dpRows[2].assists)
        assertEquals(1, dpRows[2].putOuts)

        // (b) 挟殺 1-3-6-3-6 (1アウト)
        val rundownRecords = listOf(
            rec(
                id = 10L, gameId = g.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id,
                pitchResult = "走塁イベント", playResultType = "アウト", playResultDetail = "挟殺死",
                playSequence = "1-3-6-3-6", outsBefore = 0, runnerStatusBefore = "100", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_RUNNER, battingOrder = 1, isPitchCounted = false,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 1, 0, isOut = true, outCount = 1))
            )
        )
        val rundownRows = GameStateReducer.buildScoreSheetModel(
            isTop = false, game = g, visitorTeam = oppTeam, homeTeam = myTeam,
            lineups = lineups, allPlayers = hPlayers + vPlayers, pitchRecords = rundownRecords
        ).rows
        assertEquals(1, rundownRows[0].assists)
        assertEquals(1, rundownRows[2].assists)
        assertEquals(0, rundownRows[2].putOuts)
        assertEquals(1, rundownRows[5].assists)
        assertEquals(1, rundownRows[5].putOuts)

        // (c) 振り逃げ(アウト)無経路 -> 捕手(2) A=1, 一塁手(3) PO=1
        val dtsRecords = listOf(
            rec(
                id = 20L, gameId = g.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "振り逃げ(アウト)",
                playSequence = null, runnerOutSequence = null, outsBefore = 0, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 0, isOut = true, outCount = 1))
            )
        )
        val dtsRows = GameStateReducer.buildScoreSheetModel(
            isTop = false, game = g, visitorTeam = oppTeam, homeTeam = myTeam,
            lineups = lineups, allPlayers = hPlayers + vPlayers, pitchRecords = dtsRecords
        ).rows
        assertEquals(0, dtsRows[1].putOuts)
        assertEquals(1, dtsRows[1].assists)
        assertEquals(1, dtsRows[2].putOuts)
    }

    // 9. ScoreStatsUtils の3アウトクランプ・死球分離・rate3 統一
    @Test
    fun scoreStatsUtils_threeOutClampHbpSeparationAndRate3Format() {
        val pitcherId = 201L
        val records = listOf(
            rec(
                id = 1L, gameId = 1L, batterId = 101L, pitcherId = pitcherId,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
                outsRecorded = 1
            ),
            rec(
                id = 2L, gameId = 1L, batterId = 102L, pitcherId = pitcherId,
                pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球"
            ),
            rec(
                id = 3L, gameId = 1L, batterId = 103L, pitcherId = pitcherId,
                pitchResult = "ボール", playResultType = "四死球", playResultDetail = "死球"
            ),
            rec(
                id = 4L, gameId = 1L, batterId = 104L, pitcherId = pitcherId,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "併殺打",
                outsRecorded = 2
            ),
            rec(
                id = 5L, gameId = 1L, batterId = 105L, pitcherId = pitcherId,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                outsRecorded = 1
            )
        )

        val pStats = ScoreStatsUtils.calculatePitcherStats(records, pitcherId = pitcherId)
        assertEquals(3, pStats.outsRecorded)
        assertEquals("1.0", pStats.inningsPitchedDisplay)
        assertEquals(1, pStats.walksAllowed)
        assertEquals(1, pStats.hbpAllowed)
        assertEquals(2, pStats.walksAndHbpAllowed)

        val quickBatter = QuickBatterStats(
            pa = 2, ab = 2, hits = 1, rbi = 0, walks = 0, strikeouts = 0, badges = emptyList()
        )
        assertEquals(".500", quickBatter.avgDisplay)
        assertEquals(".500", quickBatter.obpDisplay)

        val gameBatter = BatterGameStats(
            playerId = 101L, plateAppearances = 3, atBats = 2, hits = 1, walks = 1
        )
        assertEquals(".500", gameBatter.battingAverage)
        assertEquals(".667", gameBatter.onBasePercentage)
    }
}
