package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.AppBackupData
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.DrillNote
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GamePreset
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.LineupPlan
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.data.PracticePreset
import com.example.baseballscoresheet.data.RotationStationTemplate
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.ThemeMode
import com.example.baseballscoresheet.data.UmpireGameHistory
import com.example.baseballscoresheet.data.UmpireSavedState
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2-B: 高速転記モード（[FastTranscribeEngine] / [FastTranscribeViewModel]）の
 * 4経路完全一致 差分ファズテスト。
 *
 * 4経路:
 * 1. [GameStateReducer.reduceGameState] (`LiveGameState`)
 * 2. [StatsCalculator.calculate]（登録選手 `id > 0`）
 * 3. [ScoreStatsUtils.calculatePitcherStats] / [ScoreStatsUtils.calculateBatterStats]（全選手・負IDゲスト含む）
 * 4. [GameStateReducer.buildScoreSheetModel]（早稲田式スコアシート）
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FastTranscribeDifferentialFuzzTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private val visitor = Team(id = 1L, name = "先攻スターズ", abbreviation = "先", isMyTeam = false)
    private val home = Team(id = 2L, name = "後攻イーグルス", abbreviation = "後", isMyTeam = true)
    private val positions = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード",
        "ショート", "レフト", "センター", "ライト"
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun fastTranscribeGames_fourPathsStayStrictlyConsistent_seeds1To300() = runTest(testDispatcher) {
        for (seed in 1..300) {
            runSingleDifferentialGame(seed.toLong())
        }
    }

    private suspend fun runSingleDifferentialGame(seed: Long) {
        val rng = Random(seed)
        val totalInnings = if (rng.nextBoolean()) 6 else 7
        val ctx = "seed=$seed"

        val vRegistered = (1..12).map { idx ->
            Player(
                id = 100L + idx,
                teamId = visitor.id,
                name = "先$idx",
                kana = "",
                defaultUniformNumber = idx,
                throwBat = "右投右打",
                defaultPosition = if (idx <= 9) positions[idx - 1] else "控え"
            )
        }
        val hRegistered = (1..10).map { idx ->
            Player(
                id = 200L + idx,
                teamId = home.id,
                name = "後$idx",
                kana = "",
                defaultUniformNumber = idx,
                throwBat = "右投右打",
                defaultPosition = if (idx <= 9) positions[idx - 1] else "控え"
            )
        }
        // 負IDゲスト選手（打者・投手・控え）
        val guestBatterId = -1001L
        val guestPitcherId = -1002L
        val guestBenchId = -1003L
        val guestNames = mapOf(
            guestBatterId to "助っ人打者",
            guestPitcherId to "助っ人投手",
            guestBenchId to "助っ人控え"
        )
        val useDhPitcher = seed % 3L == 0L

        val gameBase = Game(
            id = 5000L + seed,
            date = "2026-10-01",
            homeTeamId = home.id,
            visitorTeamId = visitor.id,
            location = "市民球場",
            memo = "fast-fuzz-$seed",
            isFinished = false
        )

        val initialLineups = buildInitialLineups(
            gameId = gameBase.id,
            vRegistered = vRegistered,
            hRegistered = hRegistered,
            guestBatterId = guestBatterId,
            guestPitcherId = guestPitcherId,
            guestBenchId = guestBenchId,
            guestNames = guestNames,
            useDhPitcher = useDhPitcher
        )

        val allRegisteredPlayers = vRegistered + hRegistered
        val repo = FuzzFakeRepository(
            teams = listOf(visitor, home),
            players = allRegisteredPlayers,
            games = listOf(gameBase),
            lineups = initialLineups
        )
        val vm = FastTranscribeViewModel(repo, gameBase.id)
        val collectJob = testDispatcher.let { dispatcher ->
            kotlinx.coroutines.CoroutineScope(dispatcher).launch {
                vm.uiState.collect()
            }
        }

        try {
            var tieBreakerTestedInGame = false
            val tieBreakerHalfKeys = mutableSetOf<Pair<Int, Boolean>>()
            var steps = 0
            val maxSteps = 220
            var didTestFinishAndResume = false

            while (steps < maxSteps) {
                steps++
                val state = currentState(repo, gameBase.id)
                val live = state.liveState

                // リアルタイム不変条件
                assertTrue("$ctx step=$steps outs=${live.outs} out of range", live.outs in 0..2)
                val onBaseIds = listOfNotNull(live.runner1, live.runner2, live.runner3)
                assertEquals(
                    "$ctx step=$steps duplicate runners on bases: $onBaseIds",
                    onBaseIds.size,
                    onBaseIds.toSet().size
                )

                // 予定イニング到達チェック
                if (live.inning > totalInnings) break
                if (live.inning == totalInnings && !live.isTop && live.homeTotalRuns > live.visitorTotalRuns) break

                val halfKey = live.inning to live.isTop
                val roll = rng.nextInt(100)

                // 試合中盤に一度だけ試合終了〜再開を検証
                if (!didTestFinishAndResume && live.inning >= 3 && live.outs == 0 && onBaseIds.isEmpty()) {
                    var finishedId: Long? = null
                    vm.finishGame(onFinished = { finishedId = it })
                    assertEquals("$ctx finishGame should succeed", gameBase.id, finishedId)
                    assertTrue("$ctx game should be finished", repo.games.value.first().isFinished)
                    val recordCountWhileFinished = repo.pitchRecords.value.size
                    vm.recordAtBat(FastTranscribeAtBatKind.SINGLE, FastTranscribeDirection.CF)
                    assertEquals(
                        "$ctx finished game must ignore recordAtBat",
                        recordCountWhileFinished,
                        repo.pitchRecords.value.size
                    )
                    // 再開
                    repo.insertGame(repo.games.value.first().copy(isFinished = false))
                    didTestFinishAndResume = true
                    continue
                }

                when {
                    // タイブレーク配置（正常適用＋拒否ケース確認）
                    !tieBreakerTestedInGame && live.inning >= 2 && roll < 8 -> {
                        if (live.outs == 0 && onBaseIds.isEmpty() && halfKey !in tieBreakerHalfKeys) {
                            var applied = false
                            vm.applyTieBreaker(
                                mode = FastTranscribeTieBreakerMode.NO_OUT_12,
                                onApplied = { applied = true }
                            )
                            if (applied) {
                                tieBreakerHalfKeys.add(halfKey)
                                // 同回重複拒否確認
                                var dupApplied = false
                                var dupBlockedMsg: String? = null
                                vm.applyTieBreaker(
                                    mode = FastTranscribeTieBreakerMode.NO_OUT_12,
                                    onApplied = { dupApplied = true },
                                    onBlocked = { dupBlockedMsg = it }
                                )
                                assertFalse("$ctx duplicate TB must be blocked in $halfKey", dupApplied)
                                assertNotNull("$ctx duplicate TB should provide blocked reason", dupBlockedMsg)
                                tieBreakerTestedInGame = true
                            }
                        } else if (live.outs > 0 || onBaseIds.isNotEmpty()) {
                            val beforeLive = live
                            var rejectedApplied = false
                            var rejectedMsg: String? = null
                            vm.applyTieBreaker(
                                mode = FastTranscribeTieBreakerMode.NO_OUT_12,
                                onApplied = { rejectedApplied = true },
                                onBlocked = { rejectedMsg = it }
                            )
                            assertFalse("$ctx TB must be rejected when outs=${live.outs} runners=$onBaseIds", rejectedApplied)
                            assertNotNull("$ctx TB rejection message required", rejectedMsg)
                            val afterLive = currentState(repo, gameBase.id).liveState
                            assertEquals("$ctx existing runners must be preserved", beforeLive.runner1, afterLive.runner1)
                            assertEquals("$ctx existing runners must be preserved", beforeLive.runner2, afterLive.runner2)
                            assertEquals("$ctx existing runners must be preserved", beforeLive.runner3, afterLive.runner3)
                        }
                    }

                    // 拒否系タイブレーク（1死以上・走者ありのランダム確認）
                    roll == 9 && (live.outs > 0 || onBaseIds.isNotEmpty()) -> {
                        val beforeLive = live
                        var badApplied = false
                        vm.applyTieBreaker(
                            mode = FastTranscribeTieBreakerMode.NO_OUT_12,
                            onApplied = { badApplied = true }
                        )
                        assertFalse("$ctx TB must be blocked with outs=${live.outs} runners=$onBaseIds", badApplied)
                        val afterLive = currentState(repo, gameBase.id).liveState
                        assertEquals("$ctx runner1 preserved", beforeLive.runner1, afterLive.runner1)
                        assertEquals("$ctx runner2 preserved", beforeLive.runner2, afterLive.runner2)
                        assertEquals("$ctx runner3 preserved", beforeLive.runner3, afterLive.runner3)
                    }

                    // 走塁イベント（盗塁/盗塁死/重盗/暴投/捕逸/牽制死/ボーク）
                    onBaseIds.isNotEmpty() && roll in 10..24 -> {
                        val rKind = pickRunnerEvent(rng)
                        val targetBase = FastTranscribeEngine.activeRunnerBases(live).randomOrNull(rng)
                        vm.recordRunnerEvent(rKind, targetBase)
                    }

                    // 直前打席の単独・連続補正
                    state.lastAtBatRecord != null && roll in 25..38 -> {
                        val repeatCount = if (rng.nextInt(100) < 45) rng.nextInt(2, 4) else 1
                        repeat(repeatCount) {
                            val latest = currentState(repo, gameBase.id).lastAtBatRecord ?: return@repeat
                            val adjKind = pickAdjustKind(rng)
                            val beforeRbi = latest.rbi
                            val wasErrorPlay = latest.playResultType == "エラー" || latest.playResultDetail == "エラー"
                            val wasAlreadyErrorZero = wasErrorPlay && beforeRbi == 0
                            vm.adjustPreviousAtBat(adjKind)
                            val after = currentState(repo, gameBase.id).lastAtBatRecord
                            if (after != null && after.id == latest.id) {
                                // エラー得点に打点が遡及付与されないことを確認
                                if (wasAlreadyErrorZero) {
                                    assertEquals(
                                        "$ctx error play must never gain RBI after $adjKind",
                                        0,
                                        after.rbi
                                    )
                                }
                                if (adjKind == FastTranscribeAdvanceAdjustKind.ERROR_EXTRA_BASE) {
                                    assertTrue(
                                        "$ctx ERROR_EXTRA_BASE must not increase RBI ($beforeRbi -> ${after.rbi})",
                                        after.rbi <= beforeRbi
                                    )
                                }
                            }
                        }
                    }

                    // 選手交代（PH / PR / PITCHER(ベンチ・野手入替・DH isDefenseOnly) / DEFENSE）
                    roll in 39..46 -> {
                        performRandomSubstitution(vm, state, rng, guestNames)
                        // guestDisplayName が失われていないことを毎回確認
                        assertGuestNamesPreserved(ctx, repo.lineups.value, guestNames)
                    }

                    // Undo（直前操作の取り消し）
                    state.pitchRecords.isNotEmpty() && roll in 47..50 -> {
                        val beforeCount = state.pitchRecords.size
                        vm.undo()
                        val afterState = currentState(repo, gameBase.id)
                        assertTrue(
                            "$ctx undo must not fail with negative outs",
                            afterState.liveState.outs in 0..2
                        )
                        // Undo 後は必ず状態が整合していること
                        val afterOnBase = listOfNotNull(
                            afterState.liveState.runner1,
                            afterState.liveState.runner2,
                            afterState.liveState.runner3
                        )
                        assertEquals(
                            "$ctx step=$steps after undo ($beforeCount->${afterState.pitchRecords.size}) duplicate runners: $afterOnBase",
                            afterOnBase.size,
                            afterOnBase.toSet().size
                        )
                    }

                    // 打席結果入力
                    else -> {
                        val kind = pickAtBatKind(rng, live)
                        val dir = if (rng.nextInt(100) < 75) {
                            FastTranscribeDirection.entries.filter { it != FastTranscribeDirection.CF_SHALLOW }.random(rng)
                        } else {
                            null
                        }
                        vm.recordAtBat(kind, dir)
                    }
                }

                // ゲスト名が全ステップで維持されていること
                assertGuestNamesPreserved(ctx, repo.lineups.value, guestNames)
            }

            // 試合終了して4経路完全一致を検証
            var finishDone = false
            vm.finishGame(onFinished = { finishDone = true })
            assertTrue("$ctx final finishGame should succeed", finishDone)

            val finalGame = repo.games.value.first { it.id == gameBase.id }
            val finalLineups = repo.lineups.value.filter { it.gameId == gameBase.id }
            val finalRecords = repo.pitchRecords.value.filter { it.gameId == gameBase.id }.sortedBy { it.id }

            verifyFourPathsAndInvariants(
                ctx = ctx,
                game = finalGame,
                lineups = finalLineups,
                allRegisteredPlayers = allRegisteredPlayers,
                guestNames = guestNames,
                records = finalRecords
            )
        } finally {
            collectJob.cancel()
        }
    }

    private fun buildInitialLineups(
        gameId: Long,
        vRegistered: List<Player>,
        hRegistered: List<Player>,
        guestBatterId: Long,
        guestPitcherId: Long,
        guestBenchId: Long,
        guestNames: Map<Long, String>,
        useDhPitcher: Boolean
    ): List<GameLineup> = buildList {
        // ビジター: 9人スターター＋控え3人
        (0 until 9).forEach { i ->
            add(GameLineup(gameId, vRegistered[i].id, visitor.id, i + 1, positions[i], isStarter = true, uniformNumber = i + 1))
        }
        vRegistered.drop(9).forEachIndexed { i, p ->
            add(GameLineup(gameId, p.id, visitor.id, 0, "控え", isStarter = false, uniformNumber = 10 + i))
        }

        // ホーム: 負IDゲスト選手を含む
        if (useDhPitcher) {
            // DH制: 1〜9番野手/DH + isDefenseOnly投手（ゲスト投手または登録投手）
            add(GameLineup(gameId, hRegistered[0].id, home.id, 1, "DH", isStarter = true, uniformNumber = 1))
            (1..6).forEach { i ->
                add(GameLineup(gameId, hRegistered[i].id, home.id, i + 1, positions[i], isStarter = true, uniformNumber = i + 1))
            }
            add(
                GameLineup(
                    gameId = gameId,
                    playerId = guestBatterId,
                    teamId = home.id,
                    battingOrder = 8,
                    position = "センター",
                    isStarter = true,
                    uniformNumber = 88,
                    guestDisplayName = guestNames.getValue(guestBatterId)
                )
            )
            add(GameLineup(gameId, hRegistered[7].id, home.id, 9, "ライト", isStarter = true, uniformNumber = 8))
            add(
                GameLineup(
                    gameId = gameId,
                    playerId = guestPitcherId,
                    teamId = home.id,
                    battingOrder = 0,
                    position = "ピッチャー",
                    isStarter = true,
                    uniformNumber = 89,
                    isDefenseOnly = true,
                    guestDisplayName = guestNames.getValue(guestPitcherId)
                )
            )
            hRegistered.drop(8).forEachIndexed { i, p ->
                add(GameLineup(gameId, p.id, home.id, 0, "控え", isStarter = false, uniformNumber = 9 + i))
            }
        } else {
            (0 until 7).forEach { i ->
                add(GameLineup(gameId, hRegistered[i].id, home.id, i + 1, positions[i], isStarter = true, uniformNumber = i + 1))
            }
            add(
                GameLineup(
                    gameId = gameId,
                    playerId = guestBatterId,
                    teamId = home.id,
                    battingOrder = 8,
                    position = "センター",
                    isStarter = true,
                    uniformNumber = 88,
                    guestDisplayName = guestNames.getValue(guestBatterId)
                )
            )
            add(
                GameLineup(
                    gameId = gameId,
                    playerId = guestPitcherId,
                    teamId = home.id,
                    battingOrder = 9,
                    position = "ライト",
                    isStarter = true,
                    uniformNumber = 89,
                    guestDisplayName = guestNames.getValue(guestPitcherId)
                )
            )
            hRegistered.drop(7).forEachIndexed { i, p ->
                add(GameLineup(gameId, p.id, home.id, 0, "控え", isStarter = false, uniformNumber = 8 + i))
            }
        }
        add(
            GameLineup(
                gameId = gameId,
                playerId = guestBenchId,
                teamId = home.id,
                battingOrder = 0,
                position = "控え",
                isStarter = false,
                uniformNumber = 90,
                guestDisplayName = guestNames.getValue(guestBenchId)
            )
        )
    }

    private fun pickAtBatKind(rng: Random, live: LiveGameState): FastTranscribeAtBatKind {
        val contextual = FastTranscribeEngine.availableContextualAtBatKinds(live)
        val primary = listOf(
            FastTranscribeAtBatKind.SINGLE,
            FastTranscribeAtBatKind.SINGLE,
            FastTranscribeAtBatKind.SINGLE,
            FastTranscribeAtBatKind.DOUBLE,
            FastTranscribeAtBatKind.TRIPLE,
            FastTranscribeAtBatKind.HOME_RUN,
            FastTranscribeAtBatKind.WALK,
            FastTranscribeAtBatKind.HBP,
            FastTranscribeAtBatKind.STRIKEOUT,
            FastTranscribeAtBatKind.STRIKEOUT,
            FastTranscribeAtBatKind.GROUND_OUT,
            FastTranscribeAtBatKind.GROUND_OUT,
            FastTranscribeAtBatKind.FLY_OUT,
            FastTranscribeAtBatKind.FLY_OUT,
            FastTranscribeAtBatKind.ERROR
        )
        return if (rng.nextInt(100) < 35 && contextual.isNotEmpty()) {
            contextual.random(rng)
        } else {
            primary.random(rng)
        }
    }

    private fun pickRunnerEvent(rng: Random): FastTranscribeRunnerEventKind =
        FastTranscribeRunnerEventKind.entries.random(rng)

    private fun pickAdjustKind(rng: Random): FastTranscribeAdvanceAdjustKind =
        FastTranscribeAdvanceAdjustKind.entries.random(rng)

    private fun performRandomSubstitution(
        vm: FastTranscribeViewModel,
        state: FastTranscribeUiState,
        rng: Random,
        guestNames: Map<Long, String>
    ) {
        val subType = FastTranscribeSubstitutionType.entries.random(rng)
        val teamId = when (subType) {
            FastTranscribeSubstitutionType.PITCHER,
            FastTranscribeSubstitutionType.DEFENSE -> state.defenseTeamId
            FastTranscribeSubstitutionType.PINCH_HITTER,
            FastTranscribeSubstitutionType.PINCH_RUNNER -> state.activeTeamId
        }
        val teamLineups = state.lineups.filter { it.teamId == teamId }
        val activeFielders = teamLineups.filter { it.battingOrder > 0 || it.isDefenseOnly }
        val bench = teamLineups.filter { it.battingOrder == 0 && !it.isDefenseOnly && it.position == "控え" }

        when (subType) {
            FastTranscribeSubstitutionType.PITCHER -> {
                val outPitcher = teamLineups.find { it.position == "ピッチャー" } ?: return
                val candidates = (bench + activeFielders.filter { it.playerId != outPitcher.playerId && it.position != "DH" })
                val inPlayer = candidates.randomOrNull(rng) ?: return
                vm.applySubstitution(
                    subType = FastTranscribeSubstitutionType.PITCHER,
                    teamId = teamId,
                    outPlayerId = outPitcher.playerId,
                    inPlayerId = inPlayer.playerId
                )
            }

            FastTranscribeSubstitutionType.PINCH_HITTER -> {
                val outBatter = state.currentBatter ?: return
                val inPlayer = bench.randomOrNull(rng) ?: return
                vm.applySubstitution(
                    subType = FastTranscribeSubstitutionType.PINCH_HITTER,
                    teamId = teamId,
                    outPlayerId = outBatter.id,
                    inPlayerId = inPlayer.playerId
                )
            }

            FastTranscribeSubstitutionType.PINCH_RUNNER -> {
                val baseToRunner = listOfNotNull(
                    state.liveState.runner1?.let { 1 to it },
                    state.liveState.runner2?.let { 2 to it },
                    state.liveState.runner3?.let { 3 to it }
                )
                val (base, runnerId) = baseToRunner.randomOrNull(rng) ?: return
                val inPlayer = bench.randomOrNull(rng) ?: return
                vm.applySubstitution(
                    subType = FastTranscribeSubstitutionType.PINCH_RUNNER,
                    teamId = teamId,
                    outPlayerId = runnerId,
                    inPlayerId = inPlayer.playerId,
                    subBase = base
                )
            }

            FastTranscribeSubstitutionType.DEFENSE -> {
                val outPlayer = activeFielders.filter { !it.isDefenseOnly && it.position != "DH" }.randomOrNull(rng) ?: return
                val swapOrBench = (bench + activeFielders.filter { it.playerId != outPlayer.playerId && it.position != "DH" })
                val inPlayer = swapOrBench.randomOrNull(rng) ?: return
                val nextPos = if (inPlayer.playerId in guestNames.keys || inPlayer.battingOrder == 0) {
                    outPlayer.position
                } else {
                    null
                }
                vm.applySubstitution(
                    subType = FastTranscribeSubstitutionType.DEFENSE,
                    teamId = teamId,
                    outPlayerId = outPlayer.playerId,
                    inPlayerId = inPlayer.playerId,
                    newPosition = nextPos
                )
            }
        }
    }

    private fun assertGuestNamesPreserved(
        ctx: String,
        lineups: List<GameLineup>,
        guestNames: Map<Long, String>
    ) {
        for ((guestId, expectedName) in guestNames) {
            val lu = lineups.find { it.playerId == guestId }
            assertNotNull("$ctx guest lineup($guestId) missing", lu)
            assertEquals("$ctx guestDisplayName lost for $guestId", expectedName, lu?.guestDisplayName)
        }
    }

    private fun verifyFourPathsAndInvariants(
        ctx: String,
        game: Game,
        lineups: List<GameLineup>,
        allRegisteredPlayers: List<Player>,
        guestNames: Map<Long, String>,
        records: List<PitchRecord>
    ) {
        val live = GameStateReducer.reduceGameState(game, lineups, records)
        val homeSnapshot = StatsCalculator.calculate(
            teams = listOf(visitor.copy(isMyTeam = false), home.copy(isMyTeam = true)),
            players = allRegisteredPlayers,
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val visitorSnapshot = StatsCalculator.calculate(
            teams = listOf(visitor.copy(isMyTeam = true), home.copy(isMyTeam = false)),
            players = allRegisteredPlayers,
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val statsBattersById = (visitorSnapshot.batters + homeSnapshot.batters).associateBy { it.playerId }
        val statsPitchersById = (visitorSnapshot.pitchers + homeSnapshot.pitchers).associateBy { it.playerId }
        val topSheet = GameStateReducer.buildScoreSheetModel(
            isTop = true,
            game = game,
            visitorTeam = visitor,
            homeTeam = home,
            lineups = lineups,
            allPlayers = allRegisteredPlayers,
            pitchRecords = records
        )
        val botSheet = GameStateReducer.buildScoreSheetModel(
            isTop = false,
            game = game,
            visitorTeam = visitor,
            homeTeam = home,
            lineups = lineups,
            allPlayers = allRegisteredPlayers,
            pitchRecords = records
        )

        // 負値禁止チェック
        assertTrue("$ctx visitor runs>=0", live.visitorTotalRuns >= 0)
        assertTrue("$ctx home runs>=0", live.homeTotalRuns >= 0)
        assertTrue("$ctx visitor hits>=0", live.visitorTeamStats.hits >= 0)
        assertTrue("$ctx home hits>=0", live.homeTeamStats.hits >= 0)
        assertTrue("$ctx visitor LOB>=0", live.visitorTeamStats.leftOnBase >= 0)
        assertTrue("$ctx home LOB>=0", live.homeTeamStats.leftOnBase >= 0)
        assertTrue("$ctx visitor errors>=0", live.visitorTeamStats.errors >= 0)
        assertTrue("$ctx home errors>=0", live.homeTeamStats.errors >= 0)

        // チーム得点・イニング別得点（Reducer vs ScoreSheetModel）
        assertEquals("$ctx visitor total runs vs topSheet", live.visitorTotalRuns, topSheet.inningColumnStats.values.sumOf { it.runs })
        assertEquals("$ctx home total runs vs botSheet", live.homeTotalRuns, botSheet.inningColumnStats.values.sumOf { it.runs })
        assertEquals("$ctx visitor total runs vs inningScores sum", live.visitorTotalRuns, live.visitorInningScores.sum())
        assertEquals("$ctx home total runs vs inningScores sum", live.homeTotalRuns, live.homeInningScores.sum())
        assertEquals("$ctx topSheet teamStats.runs", live.visitorTotalRuns, topSheet.visitorTeamStats.runs)
        assertEquals("$ctx botSheet teamStats.runs", live.homeTotalRuns, botSheet.homeTeamStats.runs)

        // イニング列数（実レコードの最大打席回と一致）
        val topRunsByInning = topSheet.colToInning.entries
            .groupBy({ it.value }, { topSheet.inningColumnStats[it.key]?.runs ?: 0 })
            .mapValues { it.value.sum() }
        val botRunsByInning = botSheet.colToInning.entries
            .groupBy({ it.value }, { botSheet.inningColumnStats[it.key]?.runs ?: 0 })
            .mapValues { it.value.sum() }
        live.visitorInningScores.forEachIndexed { idx, score ->
            val inning = idx + 1
            assertEquals("$ctx visitor inning $inning score mismatch", score, topRunsByInning[inning] ?: 0)
        }
        live.homeInningScores.forEachIndexed { idx, score ->
            val inning = idx + 1
            assertEquals("$ctx home inning $inning score mismatch", score, botRunsByInning[inning] ?: 0)
        }

        // チーム成績（安打・四死球・三振・打点・盗塁・残塁・失策）
        assertEquals("$ctx visitor hits vs sheet", live.visitorTeamStats.hits, topSheet.visitorTeamStats.hits)
        assertEquals("$ctx home hits vs sheet", live.homeTeamStats.hits, botSheet.homeTeamStats.hits)
        assertEquals("$ctx visitor walks vs sheet", live.visitorTeamStats.walks, topSheet.visitorTeamStats.walks)
        assertEquals("$ctx home walks vs sheet", live.homeTeamStats.walks, botSheet.homeTeamStats.walks)
        assertEquals("$ctx visitor K vs sheet", live.visitorTeamStats.strikeouts, topSheet.visitorTeamStats.strikeouts)
        assertEquals("$ctx home K vs sheet", live.homeTeamStats.strikeouts, botSheet.homeTeamStats.strikeouts)
        assertEquals("$ctx visitor RBI vs sheet", live.visitorTeamStats.rbi, topSheet.visitorTeamStats.rbi)
        assertEquals("$ctx home RBI vs sheet", live.homeTeamStats.rbi, botSheet.homeTeamStats.rbi)
        assertEquals("$ctx visitor SB vs sheet", live.visitorTeamStats.stolenBases, topSheet.visitorTeamStats.stolenBases)
        assertEquals("$ctx home SB vs sheet", live.homeTeamStats.stolenBases, botSheet.homeTeamStats.stolenBases)
        assertEquals("$ctx visitor LOB vs sheet rows", live.visitorTeamStats.leftOnBase, topSheet.rows.sumOf { it.stats.leftOnBase })
        assertEquals("$ctx home LOB vs sheet rows", live.homeTeamStats.leftOnBase, botSheet.rows.sumOf { it.stats.leftOnBase })
        assertEquals("$ctx visitor errors vs sheet", live.visitorTeamStats.errors, botSheet.visitorTeamStats.errors)
        assertEquals("$ctx home errors vs sheet", live.homeTeamStats.errors, topSheet.homeTeamStats.errors)

        // 登録選手打撃成績（Reducer vs StatsCalculator vs ScoreStatsUtils）
        val allPlayerIds = (allRegisteredPlayers.map { it.id } + guestNames.keys).distinct()
        for (pid in allPlayerIds) {
            val reducerBatter = live.batterStatsMap[pid]
            val quickBatter = ScoreStatsUtils.calculateBatterStats(records, pid)
            if (reducerBatter != null) {
                assertEquals("$ctx batter($pid) PA Reducer vs Quick", reducerBatter.plateAppearances, quickBatter.pa)
                assertEquals("$ctx batter($pid) AB Reducer vs Quick", reducerBatter.atBats, quickBatter.ab)
                assertEquals("$ctx batter($pid) H Reducer vs Quick", reducerBatter.hits, quickBatter.hits)
                assertEquals("$ctx batter($pid) RBI Reducer vs Quick", reducerBatter.rbi, quickBatter.rbi)
                assertEquals("$ctx batter($pid) BB+HBP Reducer vs Quick", reducerBatter.walks + reducerBatter.hbp, quickBatter.walks)
                assertEquals("$ctx batter($pid) K Reducer vs Quick", reducerBatter.strikeouts, quickBatter.strikeouts)
            }
            if (pid > 0L) {
                val statsBatter = statsBattersById[pid]
                if (reducerBatter != null && reducerBatter.plateAppearances > 0) {
                    assertNotNull("$ctx StatsCalculator batter($pid) missing", statsBatter)
                    if (statsBatter != null) {
                        assertEquals("$ctx batter($pid) H Reducer vs Stats", reducerBatter.hits, statsBatter.hits)
                        assertEquals("$ctx batter($pid) RBI Reducer vs Stats", reducerBatter.rbi, statsBatter.rbi)
                        assertEquals("$ctx batter($pid) K Reducer vs Stats", reducerBatter.strikeouts, statsBatter.strikeouts)
                        assertEquals("$ctx batter($pid) SB Reducer vs Stats", reducerBatter.stolenBases, statsBatter.stolenBases)
                        assertEquals("$ctx batter($pid) BB+HBP Reducer vs Stats", reducerBatter.walks + reducerBatter.hbp, statsBatter.walks + statsBatter.hbp)
                    }
                }
            }
        }

        // 投手別4経路完全一致（先発・リリーフ・野手登板・負IDゲスト投手）
        val allPitcherIds = records
            .filter { GameStateReducer.isValidPlayerId(it.pitcherId) }
            .map { it.pitcherId }
            .distinct()
        for (pid in allPitcherIds) {
            val reducerP = live.pitcherStatsMap[pid] ?: continue
            val quickP = ScoreStatsUtils.calculatePitcherStats(records, pid)

            assertTrue("$ctx pitcher($pid) outs>=0", reducerP.outsRecorded >= 0)
            assertTrue("$ctx pitcher($pid) 0<=ER<=RA (Reducer): ${reducerP.earnedRuns}/${reducerP.runsAllowed}", reducerP.earnedRuns in 0..reducerP.runsAllowed)
            assertTrue("$ctx pitcher($pid) 0<=ER<=RA (Quick): ${quickP.earnedRuns}/${quickP.runsAllowed}", quickP.earnedRuns in 0..quickP.runsAllowed)

            assertEquals("$ctx pitcher($pid) RA Reducer vs Quick", reducerP.runsAllowed, quickP.runsAllowed)
            assertEquals("$ctx pitcher($pid) ER Reducer vs Quick", reducerP.earnedRuns, quickP.earnedRuns)
            assertEquals("$ctx pitcher($pid) outs Reducer vs Quick", reducerP.outsRecorded, quickP.outsRecorded)
            assertEquals("$ctx pitcher($pid) pitches Reducer vs Quick", reducerP.pitchCount, quickP.totalPitches)
            assertEquals("$ctx pitcher($pid) strikes Reducer vs Quick", reducerP.strikes, quickP.strikes)
            assertEquals("$ctx pitcher($pid) balls Reducer vs Quick", reducerP.balls, quickP.balls)

            // 登録投手は StatsCalculator とも厳密一致
            if (pid > 0L) {
                val statsP = statsPitchersById[pid]
                assertNotNull("$ctx StatsCalculator pitcher($pid) missing", statsP)
                if (statsP != null) {
                    assertTrue("$ctx pitcher($pid) 0<=ER<=RA (Stats): ${statsP.earnedRuns}/${statsP.runsAllowed}", statsP.earnedRuns in 0..statsP.runsAllowed)
                    assertEquals("$ctx pitcher($pid) RA Reducer vs Stats", reducerP.runsAllowed, statsP.runsAllowed)
                    assertEquals("$ctx pitcher($pid) ER Reducer vs Stats", reducerP.earnedRuns, statsP.earnedRuns)
                    assertEquals("$ctx pitcher($pid) outs Reducer vs Stats", reducerP.outsRecorded, statsP.outsRecorded)
                    assertEquals("$ctx pitcher($pid) pitches Reducer vs Stats", reducerP.pitchCount, statsP.pitchCount)
                    assertEquals("$ctx pitcher($pid) strikes Reducer vs Stats", reducerP.strikes, statsP.strikePitches)
                    assertEquals(
                        "$ctx pitcher($pid) balls Reducer vs Stats",
                        reducerP.balls,
                        (statsP.trackedPitches - statsP.strikePitches).coerceAtLeast(0)
                    )
                }
            }
        }

        // スコアシート側の投手成績とも一致
        val sheetPitchers = (topSheet.opponentPitchers + botSheet.opponentPitchers).associate { it.first.id to it.second }
        for ((pid, sheetP) in sheetPitchers) {
            val reducerP = live.pitcherStatsMap[pid] ?: continue
            assertEquals("$ctx pitcher($pid) RA Reducer vs Sheet", reducerP.runsAllowed, sheetP.runsAllowed)
            assertEquals("$ctx pitcher($pid) ER Reducer vs Sheet", reducerP.earnedRuns, sheetP.earnedRuns)
            assertEquals("$ctx pitcher($pid) outs Reducer vs Sheet", reducerP.outsRecorded, sheetP.outsRecorded)
            assertEquals("$ctx pitcher($pid) pitches Reducer vs Sheet", reducerP.pitchCount, sheetP.pitchCount)
            assertEquals("$ctx pitcher($pid) strikes Reducer vs Sheet", reducerP.strikes, sheetP.strikes)
            assertEquals("$ctx pitcher($pid) balls Reducer vs Sheet", reducerP.balls, sheetP.balls)
        }
    }

    private fun currentState(repo: FuzzFakeRepository, gameId: Long): FastTranscribeUiState {
        val game = repo.games.value.first { it.id == gameId }
        val lineups = repo.lineups.value.filter { it.gameId == gameId }
        val records = repo.pitchRecords.value.filter { it.gameId == gameId }.sortedBy { it.id }
        val live = GameStateReducer.reduceGameState(game, lineups, records)
        val visitorOrder = GameStateReducer.getTeamOrder(lineups, game.visitorTeamId)
        val homeOrder = GameStateReducer.getTeamOrder(lineups, game.homeTeamId)
        val activeOrder = if (live.isTop) visitorOrder else homeOrder
        val activeIdx = if (live.isTop) live.visitorBatterIndex else live.homeBatterIndex
        val batterLineup = activeOrder.getOrNull(activeIdx)
        val currentBatter = batterLineup?.let { lu ->
            repo.players.value.find { it.id == lu.playerId } ?: Player(
                id = lu.playerId,
                teamId = lu.teamId,
                name = lu.guestDisplayName.ifBlank { "助っ人" },
                kana = "",
                defaultUniformNumber = lu.uniformNumber ?: Player.UNIFORM_NUMBER_NONE,
                throwBat = "右投右打",
                defaultPosition = lu.position,
                isTemporary = lu.playerId < 0L
            )
        }
        val lastAtBat = records.lastOrNull {
            it.playResultDetail != FastTranscribeEngine.PITCH_SUPPLEMENT_DETAIL
        }?.takeIf { GameStateReducer.resolveEventType(it) == PitchRecord.EVENT_AT_BAT }

        return FastTranscribeUiState(
            isLoading = false,
            game = game,
            visitorTeam = repo.teams.value.find { it.id == game.visitorTeamId },
            homeTeam = repo.teams.value.find { it.id == game.homeTeamId },
            allPlayers = repo.players.value,
            lineups = lineups,
            substitutions = repo.substitutions.value.filter { it.gameId == gameId },
            pitchRecords = records,
            liveState = live,
            visitorOrder = visitorOrder,
            homeOrder = homeOrder,
            currentBatter = currentBatter,
            currentBattingOrderNumber = batterLineup?.battingOrder ?: (activeIdx + 1),
            lastAtBatRecord = lastAtBat
        )
    }

    private class FuzzFakeRepository(
        teams: List<Team>,
        players: List<Player>,
        games: List<Game>,
        lineups: List<GameLineup>
    ) : DataRepository {
        private val _teams = MutableStateFlow(teams)
        private val _players = MutableStateFlow(players)
        private val _games = MutableStateFlow(games)
        private val _lineups = MutableStateFlow(lineups)
        private val _substitutions = MutableStateFlow<List<GameSubstitution>>(emptyList())
        private val _pitchRecords = MutableStateFlow<List<PitchRecord>>(emptyList())
        private val _lineupPlans = MutableStateFlow<List<LineupPlan>>(emptyList())
        private val _presets = MutableStateFlow<List<GamePreset>>(emptyList())
        private val _coaches = MutableStateFlow<List<Coach>>(emptyList())
        private val _practicePlans = MutableStateFlow<List<PracticePlan>>(emptyList())
        private val _practicePresets = MutableStateFlow<List<PracticePreset>>(emptyList())
        private val _rotationStationTemplates = MutableStateFlow<List<RotationStationTemplate>>(emptyList())
        private val _drillNotes = MutableStateFlow<List<DrillNote>>(emptyList())
        private val _umpireState = MutableStateFlow<UmpireSavedState?>(null)
        private val _umpireHistories = MutableStateFlow<List<UmpireGameHistory>>(emptyList())
        private val _appSettings = MutableStateFlow(AppSettings())

        override val teams: StateFlow<List<Team>> = _teams
        override val players: StateFlow<List<Player>> = _players
        override val games: StateFlow<List<Game>> = _games
        override val lineups: StateFlow<List<GameLineup>> = _lineups
        override val substitutions: StateFlow<List<GameSubstitution>> = _substitutions
        override val pitchRecords: StateFlow<List<PitchRecord>> = _pitchRecords
        override val lineupPlans: StateFlow<List<LineupPlan>> = _lineupPlans
        override val presets: StateFlow<List<GamePreset>> = _presets
        override val coaches: StateFlow<List<Coach>> = _coaches
        override val practicePlans: StateFlow<List<PracticePlan>> = _practicePlans
        override val practicePresets: StateFlow<List<PracticePreset>> = _practicePresets
        override val rotationStationTemplates: StateFlow<List<RotationStationTemplate>> = _rotationStationTemplates
        override val drillNotes: StateFlow<List<DrillNote>> = _drillNotes
        override val umpireState: StateFlow<UmpireSavedState?> = _umpireState
        override val umpireHistories: StateFlow<List<UmpireGameHistory>> = _umpireHistories
        override val appSettings: StateFlow<AppSettings> = _appSettings

        override suspend fun insertPitchRecord(record: PitchRecord) {
            _pitchRecords.value = (_pitchRecords.value.filterNot { it.id == record.id } + record).sortedBy { it.id }
        }
        override suspend fun deleteLastPitchRecord(gameId: Long) {
            val last = _pitchRecords.value.filter { it.gameId == gameId }.maxByOrNull { it.id } ?: return
            _pitchRecords.value = _pitchRecords.value.filterNot { it.id == last.id }
        }
        override suspend fun deletePitchRecord(recordId: Long) {
            _pitchRecords.value = _pitchRecords.value.filterNot { it.id == recordId }
        }
        override suspend fun clearPitchRecordsForGame(gameId: Long) {
            _pitchRecords.value = _pitchRecords.value.filterNot { it.gameId == gameId }
        }
        override suspend fun insertTeam(team: Team) {}
        override suspend fun deleteTeam(teamId: Long) {}
        override suspend fun insertPlayer(player: Player) {}
        override suspend fun deletePlayer(playerId: Long) {}
        override suspend fun insertGame(game: Game) {
            _games.value = _games.value.filterNot { it.id == game.id } + game
        }
        override suspend fun deleteGame(gameId: Long) {}
        override suspend fun insertLineups(lineups: List<GameLineup>) { _lineups.value = lineups }
        override suspend fun insertTeamLineups(gameId: Long, teamId: Long, teamLineups: List<GameLineup>) {
            _lineups.value = _lineups.value.filterNot { it.gameId == gameId && it.teamId == teamId } + teamLineups
        }
        override suspend fun insertSubstitution(substitution: GameSubstitution) {
            _substitutions.value = _substitutions.value.filterNot { it.id == substitution.id } + substitution
        }
        override suspend fun insertSubstitutions(substitutions: List<GameSubstitution>) {
            val ids = substitutions.map { it.id }.toSet()
            _substitutions.value = _substitutions.value.filterNot { it.id in ids } + substitutions
        }
        override suspend fun deleteSubstitutions(substitutionIds: List<Long>) {
            val ids = substitutionIds.toSet()
            _substitutions.value = _substitutions.value.filterNot { it.id in ids }
        }
        override suspend fun insertLineupPlan(plan: LineupPlan) {}
        override suspend fun deleteLineupPlan(planId: Long) {}
        override suspend fun setMyTeam(teamId: Long) {}
        override fun exportGameData(gameId: Long): String? = null
        override suspend fun importGameData(jsonString: String): Boolean = false
        override suspend fun insertPreset(preset: GamePreset) {}
        override suspend fun deletePreset(presetId: Long) {}
        override suspend fun insertCoach(coach: Coach) {}
        override suspend fun deleteCoach(coachId: Long) {}
        override suspend fun insertPracticePlan(plan: PracticePlan) {}
        override suspend fun deletePracticePlan(planId: Long) {}
        override suspend fun insertPracticePreset(preset: PracticePreset) {}
        override suspend fun deletePracticePreset(presetId: Long) {}
        override suspend fun resetPracticePresetsToDefault() {}
        override suspend fun insertRotationStationTemplate(template: RotationStationTemplate) {}
        override suspend fun deleteRotationStationTemplate(templateId: Long) {}
        override suspend fun resetRotationStationTemplatesToDefault() {}
        override suspend fun insertDrillNote(note: DrillNote): Boolean = true
        override suspend fun deleteDrillNote(noteId: Long) {}
        override suspend fun toggleDrillFavorite(noteId: Long) {}
        override suspend fun saveUmpireState(state: UmpireSavedState) {}
        override suspend fun clearUmpireState() {}
        override suspend fun getUmpireState(): UmpireSavedState? = null
        override suspend fun insertUmpireHistory(history: UmpireGameHistory) {}
        override suspend fun deleteUmpireHistory(historyId: Long) {}
        override suspend fun updateThemeMode(mode: ThemeMode) {}
        override suspend fun updateDefaultSheetInnings(innings: Int) {}
        override suspend fun updateScorebookSymbols(symbols: ScorebookSymbols) {}
        override suspend fun resetScorebookSymbols() {}
        override suspend fun exportAllData(): String = "{}"
        override fun parseBackupData(jsonString: String): AppBackupData? = null
        override suspend fun importAllData(backup: AppBackupData): Boolean = false
    }
}
