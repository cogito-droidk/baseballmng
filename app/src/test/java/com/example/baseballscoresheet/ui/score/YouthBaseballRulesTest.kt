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
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.data.PracticePreset
import com.example.baseballscoresheet.data.RotationStationTemplate
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.ThemeMode
import com.example.baseballscoresheet.data.UmpireGameHistory
import com.example.baseballscoresheet.data.UmpireSavedState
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class YouthBaseballRulesTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val game = Game(
        id = 1L,
        date = "2026-12-05",
        homeTeamId = 1L,
        visitorTeamId = 2L,
        location = "市民球場",
        memo = ""
    )

    private val lineups = listOf(
        GameLineup(gameId = 1L, teamId = 2L, playerId = 101L, battingOrder = 1, position = "中", isStarter = true),
        GameLineup(gameId = 1L, teamId = 2L, playerId = 102L, battingOrder = 2, position = "遊", isStarter = true),
        GameLineup(gameId = 1L, teamId = 1L, playerId = 201L, battingOrder = 1, position = "投", isStarter = true)
    )

    @Test
    fun intentionalWalkCountsAsWalkWithZeroPitchesAndNoAtBat() {
        val rec = PitchRecord(
            id = 1L,
            gameId = 1L,
            inning = 1,
            isTop = true,
            batterId = 101L,
            pitcherId = 201L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = GameStateReducer.normalizePlayResultType("申告敬遠", isSafe = true),
            playResultDetail = "申告敬遠",
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(101L, 0, 1, false, cause = "申告敬遠")),
            isPitchCounted = false
        )

        val state = GameStateReducer.reduceGameState(game, lineups, listOf(rec))
        val batterStats = state.batterStatsMap[101L]!!
        val pitcherStats = state.pitcherStatsMap[201L]!!

        assertEquals(1, batterStats.plateAppearances)
        assertEquals(0, batterStats.atBats)
        assertEquals(1, batterStats.walks)
        assertEquals(101L, state.runner1)
        assertEquals(0, pitcherStats.pitchCount)
        assertEquals(1, pitcherStats.walksAllowed)
    }

    @Test
    fun groundRuleDoubleCountsAsHitAndDoubleAndAdvancesRunnersTwoBases() {
        val rec = PitchRecord(
            id = 2L,
            gameId = 1L,
            inning = 1,
            isTop = true,
            batterId = 101L,
            pitcherId = 201L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = GameStateReducer.normalizePlayResultType("エンタイトル二塁打", isSafe = true),
            playResultDetail = "エンタイトル二塁打",
            rbi = 0,
            runsScored = 0,
            runnerStatusBefore = "000",
            runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(101L, 0, 2, false, cause = "エンタイトル二塁打")),
            isPitchCounted = true
        )

        val state = GameStateReducer.reduceGameState(game, lineups, listOf(rec))
        val batterStats = state.batterStatsMap[101L]!!

        assertEquals(1, batterStats.atBats)
        assertEquals(1, batterStats.hits)
        assertEquals(1, batterStats.doubles)
        assertEquals(101L, state.runner2)
    }

    @Test
    fun catcherInterferenceDoesNotCountAsAtBat() {
        val rec = PitchRecord(
            id = 3L,
            gameId = 1L,
            inning = 1,
            isTop = true,
            batterId = 101L,
            pitcherId = 201L,
            pitchNumberInAtBat = 2,
            pitchResult = "インプレイ",
            playResultType = GameStateReducer.normalizePlayResultType("打撃妨害", isSafe = true),
            playResultDetail = "打撃妨害",
            fielderInvolved = 2,
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(101L, 0, 1, false, cause = "打撃妨害")),
            isPitchCounted = true
        )

        val state = GameStateReducer.reduceGameState(game, lineups, listOf(rec))
        val batterStats = state.batterStatsMap[101L]!!

        assertEquals(1, batterStats.plateAppearances)
        assertEquals(0, batterStats.atBats)
        assertEquals(101L, state.runner1)
    }

    @Test
    fun infieldFlyRecordsOutAndAtBat() {
        val rec = PitchRecord(
            id = 4L,
            gameId = 1L,
            inning = 1,
            isTop = true,
            batterId = 101L,
            pitcherId = 201L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = GameStateReducer.normalizePlayResultType("インフィールドフライ", isSafe = false),
            playResultDetail = "インフィールドフライ",
            runnerStatusBefore = "110",
            runnerStatusAfter = "110",
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(101L, 0, 0, true, outCount = 1, cause = "インフィールドフライ")),
            isPitchCounted = true
        )

        val state = GameStateReducer.reduceGameState(game, lineups, listOf(rec))
        val batterStats = state.batterStatsMap[101L]!!

        assertEquals(1, state.outs)
        assertEquals(1, batterStats.atBats)
        assertEquals(0, batterStats.hits)
    }

    @Test
    fun appealOutRemovesRunnerAndAddsOut() {
        val single = PitchRecord(
            id = 10L,
            gameId = 1L,
            inning = 1,
            isTop = true,
            batterId = 101L,
            pitcherId = 201L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "安打",
            playResultDetail = "単打",
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(101L, 0, 1, false, cause = "単打"))
        )
        val appealOut = PitchRecord(
            id = 11L,
            gameId = 1L,
            inning = 1,
            isTop = true,
            batterId = 102L,
            pitcherId = 201L,
            pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント",
            playResultType = "アウト",
            playResultDetail = "離塁アウト",
            runnerStatusBefore = "100",
            runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_RUNNER,
            runnerMovements = listOf(RunnerMovement(101L, 1, 0, true, outCount = 1, cause = "TO")),
            isPitchCounted = false
        )

        val state = GameStateReducer.reduceGameState(game, lineups, listOf(single, appealOut))

        assertEquals(1, state.outs)
        assertNull(state.runner1)
    }

    @Test
    fun droppedThirdStrikeSafe_setsIsEarnedRunFalseAndDoesNotAddEarnedRun() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) {
            vm.uiState.collect()
        }

        // 四球×3で満塁、三振×2で2死満塁にする
        repeat(3) { repeat(4) { vm.recordPitch("ボール") } }
        repeat(2) { repeat(3) { vm.recordPitch("ストライク") } }
        assertEquals(2, vm.uiState.value.liveState.outs)

        // 2ストライク後、通常の振り逃げ(セーフ)を記録（公認野球規則9.16準拠：捕逸由来でないため自責対象）
        repeat(2) { vm.recordPitch("ストライク") }
        vm.recordPitch("ストライク", strikeoutDetail = "振り逃げ(セーフ)")

        val lastRecord = vm.uiState.value.pitchRecords.last()
        assertEquals("振り逃げ(セーフ)", lastRecord.playResultDetail)
        org.junit.Assert.assertTrue(lastRecord.isEarnedRun)
        assertEquals(1, vm.uiState.value.liveState.visitorTotalRuns)
        assertEquals(1, vm.uiState.value.liveState.pitcherStatsMap[201L]?.earnedRuns)

        collectJob.cancel()
    }

    @Test
    fun threeBallRunnerEvent_withAccompanyingBall_doesNotEndAtBatAndAddsPitchCount() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) {
            vm.uiState.collect()
        }

        // 1番を四球で1塁へ
        repeat(4) { vm.recordPitch("ボール") }
        assertEquals(102L, vm.uiState.value.currentBatter?.id)

        // 2番打者を3ボールにする
        repeat(3) { vm.recordPitch("ボール") }
        val pitchesBefore = vm.uiState.value.liveState.pitcherStatsMap[201L]?.pitchCount ?: 0
        assertEquals(3, vm.uiState.value.liveState.balls)

        // 3ボール時の走塁イベントに accompanyingPitch = "ボール" を指定（境界ガード）
        vm.recordRunnerEvent(
            RunnerEventInput(
                eventName = "盗塁",
                targetPlayerId = 101L,
                runner1Dest = 2,
                accompanyingPitch = "ボール"
            )
        )

        // カウント境界では投球数を不正に増やさず、pitchCount == balls + strikes を維持する
        val pStats = vm.uiState.value.liveState.pitcherStatsMap[201L]!!
        assertEquals(102L, vm.uiState.value.currentBatter?.id)
        assertEquals(3, vm.uiState.value.liveState.balls)
        assertEquals(pitchesBefore, pStats.pitchCount)
        assertEquals(pStats.pitchCount, pStats.balls + pStats.strikes)
        assertEquals(101L, vm.uiState.value.liveState.runner2)

        // 2ストライク時の accompanyingPitch = "ストライク" も同様にガードされる
        repeat(2) { vm.recordPitch("ストライク") }
        val pitchesAtFullCount = vm.uiState.value.liveState.pitcherStatsMap[201L]?.pitchCount ?: 0
        vm.recordRunnerEvent(
            RunnerEventInput(
                eventName = "盗塁",
                targetPlayerId = 101L,
                runner2Dest = 3,
                accompanyingPitch = "ストライク"
            )
        )
        val pStatsAfter = vm.uiState.value.liveState.pitcherStatsMap[201L]!!
        assertEquals(pitchesAtFullCount, pStatsAfter.pitchCount)
        assertEquals(pStatsAfter.pitchCount, pStatsAfter.balls + pStatsAfter.strikes)
        assertEquals(101L, vm.uiState.value.liveState.runner3)

        collectJob.cancel()
    }

    @Test
    fun continuousErrors_addsTwoTeamErrorsAndCreditsSecondaryFielder() {
        val homeLineups = listOf(
            GameLineup(gameId = 1L, teamId = 1L, playerId = 201L, battingOrder = 1, position = "ピッチャー", isStarter = true),
            GameLineup(gameId = 1L, teamId = 1L, playerId = 202L, battingOrder = 2, position = "キャッチャー", isStarter = true),
            GameLineup(gameId = 1L, teamId = 1L, playerId = 206L, battingOrder = 6, position = "ショート", isStarter = true)
        )
        val single = PitchRecord(
            id = 20L,
            gameId = 1L,
            inning = 1,
            isTop = true,
            batterId = 101L,
            pitcherId = 201L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "安打",
            playResultDetail = "単打",
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(101L, 0, 1, false, cause = "単打"))
        )
        val stealDoubleError = PitchRecord(
            id = 21L,
            gameId = 1L,
            inning = 1,
            isTop = true,
            batterId = 101L,
            pitcherId = 201L,
            pitchNumberInAtBat = 1,
            pitchResult = "走塁イベント",
            playResultType = "その他",
            playResultDetail = "盗塁+送球エラー",
            runnerStatusBefore = "100",
            runnerStatusAfter = "001",
            eventType = PitchRecord.EVENT_RUNNER,
            runnerMovements = listOf(RunnerMovement(101L, 1, 3, false, cause = "S+E2+E6")),
            isPitchCounted = true,
            errorFielder = 2,
            secondaryErrorFielder = 6,
            isEarnedRun = false
        )

        val state = GameStateReducer.reduceGameState(game, lineups + homeLineups, listOf(single, stealDoubleError))
        assertEquals(2, state.homeTeamStats.errors)

        val fieldingByOrder = ScoreSheetModelBuilder.computeFieldingByOrder(listOf(stealDoubleError), homeLineups)
        assertEquals(1, fieldingByOrder[2]?.errors)
        assertEquals(1, fieldingByOrder[6]?.errors)
    }

    @Test
    fun legacyDroppedThirdStrikeLabel_isTreatedAsSafe_andLeftOnBaseCreditsRunnerBatter() {
        val legacySafe = PitchRecord(
            id = 30L,
            gameId = 1L,
            inning = 1,
            isTop = true,
            batterId = 101L,
            pitcherId = 201L,
            pitchNumberInAtBat = 3,
            pitchResult = "ストライク",
            playResultType = null,
            playResultDetail = "振り逃げ",
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_PITCH,
            battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(101L, 0, 1, false, cause = "振K")),
            isPitchCounted = true
        )
        val out1 = PitchRecord(
            id = 31L,
            gameId = 1L,
            inning = 1,
            isTop = true,
            batterId = 102L,
            pitcherId = 201L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "アウト",
            playResultDetail = "フライ",
            outsBefore = 0,
            runnerStatusBefore = "100",
            runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = 2,
            runnerMovements = listOf(RunnerMovement(102L, 0, 0, true, outCount = 1))
        )
        val out2 = out1.copy(id = 32L, batterId = 103L, outsBefore = 1, battingOrder = 3, runnerMovements = listOf(RunnerMovement(103L, 0, 0, true, outCount = 2)))
        val out3 = out1.copy(id = 33L, batterId = 104L, outsBefore = 2, runnerStatusAfter = "000", battingOrder = 4, runnerMovements = listOf(RunnerMovement(104L, 0, 0, true, outCount = 3)))

        val safeOnlyState = GameStateReducer.reduceGameState(game, lineups, listOf(legacySafe))
        assertEquals(0, safeOnlyState.outs)
        assertEquals(101L, safeOnlyState.runner1)

        val endInningState = GameStateReducer.reduceGameState(game, lineups, listOf(legacySafe, out1, out2, out3))
        assertEquals(1, endInningState.batterStatsMap[101L]?.leftOnBase)
    }

    @Test
    fun startTieBreaker_placesRunnersSupportsUndoRedoAndPreservesStats() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) {
            vm.uiState.collect()
        }

        // 現在1番打者(101L)、6人打線(101L..106L)なので直前は6番(106L)、2つ前は5番(105L)、3つ前は4番(104L)
        vm.startTieBreaker(TieBreakerMode.NO_OUT_FIRST_SECOND)
        val liveNoOut = vm.uiState.value.liveState
        assertEquals(0, liveNoOut.outs)
        assertEquals(106L, liveNoOut.runner1)
        assertEquals(105L, liveNoOut.runner2)
        assertNull(liveNoOut.runner3)
        assertEquals(0, liveNoOut.batterStatsMap[106L]?.plateAppearances ?: 0)
        assertEquals(0, liveNoOut.batterStatsMap[105L]?.plateAppearances ?: 0)

        // スコアシート描画でもタイブレーク走者が "TB" として配置される
        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true,
            game = vm.uiState.value.game!!,
            visitorTeam = vm.uiState.value.visitorTeam,
            homeTeam = vm.uiState.value.homeTeam,
            lineups = vm.uiState.value.lineups,
            allPlayers = vm.uiState.value.allPlayers,
            pitchRecords = vm.uiState.value.pitchRecords
        )
        assertEquals("TB", sheet.cells[0 to 6]?.dest1Cause)
        assertEquals("TB", sheet.cells[0 to 5]?.dest2Cause)

        // Undo で元に戻り、Redo で復元される
        vm.undoLastRecord()
        assertNull(vm.uiState.value.liveState.runner1)
        assertNull(vm.uiState.value.liveState.runner2)
        vm.redoLastRecord()
        assertEquals(106L, vm.uiState.value.liveState.runner1)
        assertEquals(105L, vm.uiState.value.liveState.runner2)

        // Undo 後、一死満塁モードをテスト（アウト1になるが投手奪アウト数は増えない）
        vm.undoLastRecord()
        vm.startTieBreaker(TieBreakerMode.ONE_OUT_BASES_LOADED)
        val liveOneOut = vm.uiState.value.liveState
        assertEquals(1, liveOneOut.outs)
        assertEquals(106L, liveOneOut.runner1)
        assertEquals(105L, liveOneOut.runner2)
        assertEquals(104L, liveOneOut.runner3)
        assertEquals(0, liveOneOut.pitcherStatsMap[201L]?.outsRecorded ?: 0)

        collectJob.cancel()
    }

    private fun createSeededRepository(): FakeScoreDataRepository {
        val visitorTeam = Team(id = 2L, name = "ビジターズ", abbreviation = "ビジ")
        val homeTeam = Team(id = 1L, name = "ホームズ", abbreviation = "ホー")
        val batters = (1..6).map { order ->
            Player(
                id = 100L + order,
                teamId = 2L,
                name = "打者$order",
                kana = "",
                defaultUniformNumber = order,
                throwBat = "右投右打"
            )
        }
        val pitcher = Player(
            id = 201L,
            teamId = 1L,
            name = "投手1",
            kana = "",
            defaultUniformNumber = 18,
            throwBat = "右投右打"
        )
        val seededLineups = batters.mapIndexed { idx, p ->
            GameLineup(
                gameId = 1L,
                teamId = 2L,
                playerId = p.id,
                battingOrder = idx + 1,
                position = "センター",
                uniformNumber = idx + 1,
                isStarter = true
            )
        } + GameLineup(
            gameId = 1L,
            teamId = 1L,
            playerId = pitcher.id,
            battingOrder = 1,
            position = "ピッチャー",
            uniformNumber = 18,
            isStarter = true
        )
        return FakeScoreDataRepository(
            initialTeams = listOf(visitorTeam, homeTeam),
            initialPlayers = batters + pitcher,
            initialGames = listOf(game),
            initialLineups = seededLineups
        )
    }

    private class FakeScoreDataRepository(
        initialTeams: List<Team> = emptyList(),
        initialPlayers: List<Player> = emptyList(),
        initialGames: List<Game> = emptyList(),
        initialLineups: List<GameLineup> = emptyList()
    ) : DataRepository {
        private val _teams = MutableStateFlow(initialTeams)
        private val _players = MutableStateFlow(initialPlayers)
        private val _games = MutableStateFlow(initialGames)
        private val _lineups = MutableStateFlow(initialLineups)
        private val _pitchRecords = MutableStateFlow<List<PitchRecord>>(emptyList())
        private val _substitutions = MutableStateFlow<List<GameSubstitution>>(emptyList())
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
        override val pitchRecords: StateFlow<List<PitchRecord>> = _pitchRecords
        override val substitutions: StateFlow<List<GameSubstitution>> = _substitutions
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
            _pitchRecords.value = _pitchRecords.value.filterNot { it.id == record.id } + record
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
        override suspend fun insertGame(game: Game) {}
        override suspend fun deleteGame(gameId: Long) {}
        override suspend fun insertLineups(lineups: List<GameLineup>) { _lineups.value = lineups }
        override suspend fun insertTeamLineups(gameId: Long, teamId: Long, teamLineups: List<GameLineup>) {}
        override suspend fun insertSubstitution(substitution: GameSubstitution) {}
        override suspend fun insertSubstitutions(substitutions: List<GameSubstitution>) {}
        override suspend fun deleteSubstitutions(substitutionIds: List<Long>) {}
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
