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
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import com.example.baseballscoresheet.ui.detail.ScorebookConfig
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class ScoreAuditSwarmRegressionTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun dhPitcherWithZeroBattingOrder_isResolvedAsCurrentPitcherAndExcludedFromBench() = runTest(testDispatcher) {
        val visitor = Team(id = 10L, name = "先攻", abbreviation = "先")
        val home = Team(id = 20L, name = "後攻", abbreviation = "後")
        val batter = Player(id = 101L, teamId = 10L, name = "打者1", kana = "", defaultUniformNumber = 1, throwBat = "右投右打")
        val dhBatter = Player(id = 201L, teamId = 20L, name = "DH選手", kana = "", defaultUniformNumber = 10, throwBat = "右投右打")
        val dhPitcher = Player(id = 202L, teamId = 20L, name = "専任投手", kana = "", defaultUniformNumber = 18, throwBat = "右投右打")
        val benchPitcher = Player(id = 203L, teamId = 20L, name = "控え投手", kana = "", defaultUniformNumber = 19, throwBat = "左投左打")
        val game = Game(id = 1L, date = "2026-12-25", visitorTeamId = 10L, homeTeamId = 20L, location = "", memo = "")
        val lineups = listOf(
            GameLineup(gameId = 1L, teamId = 10L, playerId = 101L, battingOrder = 1, position = "センター", uniformNumber = 1, isStarter = true),
            GameLineup(gameId = 1L, teamId = 20L, playerId = 201L, battingOrder = 1, position = "DH", uniformNumber = 10, isStarter = true),
            GameLineup(gameId = 1L, teamId = 20L, playerId = 202L, battingOrder = 0, position = "ピッチャー", uniformNumber = 18, isStarter = true)
        )
        val repo = FakeRepository(
            initialTeams = listOf(visitor, home),
            initialPlayers = listOf(batter, dhBatter, dhPitcher, benchPitcher),
            initialGames = listOf(game),
            initialLineups = lineups
        )
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        val state = vm.uiState.value
        assertEquals(202L, state.homeCurrentPitcher?.id)
        assertEquals(202L, state.currentPitcher?.id)
        // DH専任投手は出場中扱いとなり控え候補から除外される
        assertFalse(state.benchCandidatesForTeam(20L).any { it.first.id == 202L })
        assertTrue(state.benchCandidatesForTeam(20L).any { it.first.id == 203L })
        assertFalse(state.pitcherCandidatesForTeam(20L).any { it.first.id == 202L })

        job.cancel()
    }

    @Test
    fun resumedGameWithNormalRecord_enablesUndoAndDeletesLastRecord() = runTest(testDispatcher) {
        val existingRecord = PitchRecord(
            id = 50L,
            gameId = 1L,
            inning = 1,
            isTop = true,
            batterId = 101L,
            pitcherId = 201L,
            pitchNumberInAtBat = 1,
            pitchResult = "ボール",
            eventType = PitchRecord.EVENT_PITCH,
            runnerStatusBefore = "000",
            runnerStatusAfter = "000"
        )
        val repo = createSeededRepository(initialRecords = listOf(existingRecord))
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        assertTrue(vm.uiState.value.canUndo)
        vm.undoLastRecord()
        assertTrue(vm.uiState.value.pitchRecords.isEmpty())
        assertTrue(vm.uiState.value.canRedo)

        job.cancel()
    }

    @Test
    fun quickDroppedThirdStrike_guardsUnderTwoStrikesAndFirstBaseOccupiedWithLessThanTwoOuts() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        // 0ストライクでは無視される
        vm.recordQuickDroppedThirdStrike(isSafe = true)
        assertTrue(vm.uiState.value.pitchRecords.isEmpty())

        // 2ストライク・1塁空きでは記録され、走者進塁 cause が 振K になる
        vm.recordPitch("ストライク")
        vm.recordPitch("ストライク")
        vm.recordQuickDroppedThirdStrike(isSafe = true)
        val dtsRecord = vm.uiState.value.pitchRecords.last()
        assertEquals("振り逃げ(セーフ)", dtsRecord.playResultDetail)
        assertEquals(ScorebookConfig.symbols.droppedThirdStrike, dtsRecord.runnerMovements.firstOrNull { it.fromBase == 0 }?.cause)
        assertEquals("100", dtsRecord.runnerStatusAfter)

        // 0死1塁・2ストライクでは1塁埋まり・2死未満のため無視される
        vm.recordPitch("ストライク")
        vm.recordPitch("ストライク")
        val countBeforeBlocked = vm.uiState.value.pitchRecords.size
        vm.recordQuickDroppedThirdStrike(isSafe = true)
        assertEquals(countBeforeBlocked, vm.uiState.value.pitchRecords.size)

        job.cancel()
    }

    @Test
    fun substitutions_preserveIsStarterFlagForOutgoingStarter() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        vm.substituteBatter(benchPlayerId = 102L)
        val outgoingBatterLineup = vm.uiState.value.lineups.find { it.playerId == 101L }
        assertNotNull(outgoingBatterLineup)
        assertTrue(outgoingBatterLineup?.isStarter == true)
        assertEquals(0, outgoingBatterLineup?.battingOrder)

        vm.substitutePitcher(candidatePlayerId = 202L)
        val outgoingPitcherLineup = vm.uiState.value.lineups.find { it.playerId == 201L }
        assertNotNull(outgoingPitcherLineup)
        assertTrue(outgoingPitcherLineup?.isStarter == true)

        job.cancel()
    }

    @Test
    fun quickEditPlayerAndUpdateTeamPlayer_syncGameLineupUniformNumber() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        val batter = vm.uiState.value.allPlayers.first { it.id == 101L }
        vm.quickEditPlayer(player = batter, newName = "山田改", newUniformNumber = 77)
        assertEquals(77, vm.uiState.value.lineups.find { it.playerId == 101L }?.uniformNumber)
        assertEquals(77, vm.uiState.value.allPlayers.find { it.id == 101L }?.defaultUniformNumber)

        val pitcher = vm.uiState.value.allPlayers.first { it.id == 201L }
        vm.updateTeamPlayer(player = pitcher, newName = "佐藤改", newUniformNumber = 88)
        assertEquals(88, vm.uiState.value.lineups.find { it.playerId == 201L }?.uniformNumber)
        assertEquals(88, vm.uiState.value.allPlayers.find { it.id == 201L }?.defaultUniformNumber)

        job.cancel()
    }

    @Test
    fun tieBreaker_restoresOneOutFromOutsBeforeOrMemoAndBlocksNonZeroOutsStart() = runTest(testDispatcher) {
        val game = Game(id = 1L, date = "2026-12-25", visitorTeamId = 10L, homeTeamId = 20L, location = "", memo = "")
        val visitor = Team(id = 10L, name = "先攻", abbreviation = "先")
        val home = Team(id = 20L, name = "後攻", abbreviation = "後")
        val players = listOf(
            Player(id = 101L, teamId = 10L, name = "打者1", kana = "", defaultUniformNumber = 1, throwBat = "右投右打"),
            Player(id = 102L, teamId = 10L, name = "打者2", kana = "", defaultUniformNumber = 2, throwBat = "右投右打"),
            Player(id = 103L, teamId = 10L, name = "打者3", kana = "", defaultUniformNumber = 3, throwBat = "右投右打"),
            Player(id = 201L, teamId = 20L, name = "投手1", kana = "", defaultUniformNumber = 18, throwBat = "右投右打")
        )
        val lineups = listOf(
            GameLineup(gameId = 1L, teamId = 10L, playerId = 101L, battingOrder = 1, position = "センター", uniformNumber = 1, isStarter = true),
            GameLineup(gameId = 1L, teamId = 10L, playerId = 102L, battingOrder = 2, position = "レフト", uniformNumber = 2, isStarter = true),
            GameLineup(gameId = 1L, teamId = 10L, playerId = 103L, battingOrder = 3, position = "ライト", uniformNumber = 3, isStarter = true),
            GameLineup(gameId = 1L, teamId = 20L, playerId = 201L, battingOrder = 1, position = "ピッチャー", uniformNumber = 18, isStarter = true)
        )
        val tbRecord = PitchRecord(
            id = 10L,
            gameId = 1L,
            inning = 8,
            isTop = true,
            batterId = 101L,
            pitcherId = 201L,
            pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント",
            playResultType = "その他",
            playResultDetail = "タイブレーク配置",
            outsBefore = 1,
            runnerStatusBefore = "000",
            runnerStatusAfter = "110",
            eventType = PitchRecord.EVENT_RUNNER,
            isPitchCounted = false,
            memo = "一死一・二塁タイブレーク",
            runnerMovements = listOf(
                RunnerMovement(playerId = 102L, fromBase = 0, toBase = 1),
                RunnerMovement(playerId = 103L, fromBase = 0, toBase = 2)
            )
        )

        val live = GameStateReducer.reduceGameState(game, lineups, listOf(tbRecord))
        assertEquals(1, live.outs)
        assertEquals(102L, live.runner1)
        assertEquals(103L, live.runner2)
        assertFalse(PitchRecordEditHelper.isEditablePlayRecord(tbRecord))

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true,
            game = game,
            visitorTeam = visitor,
            homeTeam = home,
            lineups = lineups,
            allPlayers = players,
            pitchRecords = listOf(tbRecord)
        )
        assertTrue(sheet.rows.isNotEmpty())

        // 1死状態では startTieBreaker が無視される
        val repo = FakeRepository(
            initialTeams = listOf(visitor, home),
            initialPlayers = players,
            initialGames = listOf(game),
            initialLineups = lineups,
            initialRecords = listOf(tbRecord)
        )
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }
        vm.startTieBreaker(TieBreakerMode.NO_OUT_FIRST_SECOND)
        assertEquals(1, vm.uiState.value.pitchRecords.size)
        job.cancel()
    }

    @Test
    fun normalizeHalfInningAfterEdit_recalculatesRunsRbiOutsAndNeutralizesOrphanedSteal() {
        val batter1Out = PitchRecord(
            id = 1L,
            gameId = 1L,
            inning = 1,
            isTop = true,
            batterId = 101L,
            pitcherId = 201L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "アウト",
            playResultDetail = "ゴロ",
            outsBefore = 0,
            outsRecorded = 1,
            runnerStatusBefore = "000",
            runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(RunnerMovement(playerId = 101L, fromBase = 0, toBase = 0, isOut = true, outCount = 1))
        )
        // 元々1塁走者101が盗塁して生還した記録（101がアウトへ編集されたため走者消滅）
        val orphanedSteal = PitchRecord(
            id = 2L,
            gameId = 1L,
            inning = 1,
            isTop = true,
            batterId = 102L,
            pitcherId = 201L,
            pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント",
            playResultType = "その他",
            playResultDetail = "盗塁",
            outsBefore = 0,
            runsScored = 1,
            rbi = 0,
            runnerStatusBefore = "100",
            runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_RUNNER,
            runnerMovements = listOf(RunnerMovement(playerId = 101L, fromBase = 1, toBase = 4, cause = "S"))
        )

        val changed = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
            allRecords = listOf(batter1Out, orphanedSteal),
            inning = 1,
            isTop = true,
            editedRecordId = 1L
        )
        val normalizedSteal = changed.find { it.id == 2L }
        assertNotNull(normalizedSteal)
        assertTrue(normalizedSteal?.runnerMovements?.isEmpty() == true)
        assertEquals(0, normalizedSteal?.runsScored)
        assertEquals(0, normalizedSteal?.rbi)
        assertEquals("000", normalizedSteal?.runnerStatusBefore)
        assertEquals("000", normalizedSteal?.runnerStatusAfter)
        assertEquals("その他進塁", normalizedSteal?.playResultDetail)
    }

    @Test
    fun applyPlayResultEdit_syncsRunnerErrorFielderWildPitchPassedBallAndDoubleToSingle() {
        val wpRecord = PitchRecord(
            id = 10L,
            gameId = 1L,
            inning = 2,
            isTop = true,
            batterId = 101L,
            pitcherId = 201L,
            pitchNumberInAtBat = 1,
            pitchResult = "走塁イベント",
            playResultType = "その他",
            playResultDetail = "暴投",
            runnerStatusBefore = "001",
            runnerStatusAfter = "000",
            runsScored = 1,
            isEarnedRun = true,
            eventType = PitchRecord.EVENT_RUNNER,
            runnerMovements = listOf(RunnerMovement(playerId = 100L, fromBase = 3, toBase = 4, cause = "WP"))
        )
        val toPb = PitchRecordEditHelper.applyPlayResultEdit(
            record = wpRecord,
            newDetail = "捕逸",
            fielderInvolved = 2,
            rbi = 0,
            runsScored = 1,
            isEarnedRun = false,
            batterId = 101L,
            pitcherId = 201L
        )
        assertEquals("PB", toPb.runnerMovements.first().cause)
        assertNull(toPb.errorFielder)

        val rundownErr = PitchRecordEditHelper.applyPlayResultEdit(
            record = wpRecord,
            newDetail = "挟殺エラー",
            fielderInvolved = 5,
            rbi = 0,
            runsScored = 1,
            isEarnedRun = false,
            batterId = 101L,
            pitcherId = 201L
        )
        assertEquals(5, rundownErr.errorFielder)

        // 二塁打（エラーなし）→単打で打者の到達塁が2→1に補正される
        val doubleRecord = PitchRecord(
            id = 11L,
            gameId = 1L,
            inning = 2,
            isTop = true,
            batterId = 101L,
            pitcherId = 201L,
            pitchNumberInAtBat = 2,
            pitchResult = "インプレイ",
            playResultType = "安打",
            playResultDetail = "二塁打",
            fielderInvolved = 7,
            errorFielder = null,
            runnerStatusBefore = "000",
            runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(RunnerMovement(playerId = 101L, fromBase = 0, toBase = 2))
        )
        val toSingle = PitchRecordEditHelper.applyPlayResultEdit(
            record = doubleRecord,
            newDetail = "単打",
            fielderInvolved = 7,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 101L,
            pitcherId = 201L
        )
        assertEquals(1, toSingle.runnerMovements.first { it.playerId == 101L }.toBase)
        assertEquals("100", toSingle.runnerStatusAfter)
    }

    @Test
    fun applyPlayRecordEdit_handlesDoublePlayPreservesSpecialSequenceAndClearsSecondaryError() {
        val groundOutWithRunner = PitchRecord(
            id = 20L,
            gameId = 1L,
            inning = 3,
            isTop = true,
            batterId = 102L,
            pitcherId = 201L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "エラー",
            playResultDetail = "エラー",
            playSequence = "1・4-3",
            fielderInvolved = 1,
            errorFielder = 4,
            secondaryErrorFielder = 3,
            outsBefore = 0,
            runnerStatusBefore = "100",
            runnerStatusAfter = "110",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(
                RunnerMovement(playerId = 102L, fromBase = 0, toBase = 1),
                RunnerMovement(playerId = 101L, fromBase = 1, toBase = 2)
            )
        )

        val editedDp = applyPlayRecordEdit(
            record = groundOutWithRunner,
            selectedFielders = listOf(1, 4, 3),
            memo = "併殺へ修正",
            isPending = false,
            newPlayResultDetail = "併殺打"
        )
        // 野手番号が一致するため "1・4-3" の中点が破壊されず保持される
        assertEquals("1・4-3", editedDp.playSequence)
        // 併殺打化で打者＋1塁走者の2人がアウトになり塁上が空になる
        assertEquals(2, editedDp.runnerMovements.count { it.isOut })
        assertEquals("000", editedDp.runnerStatusAfter)
        // エラーから併殺打へ変わったため secondaryErrorFielder がクリアされる
        assertNull(editedDp.errorFielder)
        assertNull(editedDp.secondaryErrorFielder)
    }

    @Test
    fun wasedaNotationAndScoreStatsUtils_followConventions() {
        assertEquals(
            "IP-4",
            resolveRunnerEventCauseCode(
                eventName = "守備妨害",
                errorFielder = null,
                playSequence = "4",
                isOut = true
            )
        )

        // インフィールドフライ有効条件: 2死未満かつ1・2塁埋まり
        assertTrue(ScoreStatsUtils.isPlayDetailEnabled("インフィールドフライ", outs = 0, hasRunners = true, hasRunner1 = true, hasRunner2 = true, hasRunner3 = false))
        assertTrue(ScoreStatsUtils.isPlayDetailEnabled("インフィールドフライ", outs = 1, hasRunners = true, hasRunner1 = true, hasRunner2 = true, hasRunner3 = true))
        assertFalse(ScoreStatsUtils.isPlayDetailEnabled("インフィールドフライ", outs = 2, hasRunners = true, hasRunner1 = true, hasRunner2 = true, hasRunner3 = false))
        assertFalse(ScoreStatsUtils.isPlayDetailEnabled("インフィールドフライ", outs = 0, hasRunners = true, hasRunner1 = true, hasRunner2 = false, hasRunner3 = true))

        // Locale.US による時刻フォーマット（非ASCIIロケールでもASCII数字）
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale("ar", "EG"))
            assertEquals("09:05", ScoreStatsUtils.calculateEndTime("08:00", 65))
        } finally {
            Locale.setDefault(previousLocale)
        }
    }

    private fun createSeededRepository(initialRecords: List<PitchRecord> = emptyList()): FakeRepository {
        val visitor = Team(id = 10L, name = "先攻", abbreviation = "先")
        val home = Team(id = 20L, name = "後攻", abbreviation = "後")
        val batter1 = Player(id = 101L, teamId = 10L, name = "山田", kana = "", defaultUniformNumber = 1, throwBat = "右投右打")
        val batter2 = Player(id = 102L, teamId = 10L, name = "田中", kana = "", defaultUniformNumber = 12, throwBat = "左投左打")
        val pitcher1 = Player(id = 201L, teamId = 20L, name = "佐藤", kana = "", defaultUniformNumber = 18, throwBat = "右投右打")
        val pitcher2 = Player(id = 202L, teamId = 20L, name = "鈴木", kana = "", defaultUniformNumber = 19, throwBat = "右投右打")
        val game = Game(id = 1L, date = "2026-12-25", visitorTeamId = 10L, homeTeamId = 20L, location = "", memo = "")
        val lineups = listOf(
            GameLineup(gameId = 1L, teamId = 10L, playerId = 101L, battingOrder = 1, position = "センター", uniformNumber = 1, isStarter = true),
            GameLineup(gameId = 1L, teamId = 20L, playerId = 201L, battingOrder = 1, position = "ピッチャー", uniformNumber = 18, isStarter = true)
        )
        return FakeRepository(
            initialTeams = listOf(visitor, home),
            initialPlayers = listOf(batter1, batter2, pitcher1, pitcher2),
            initialGames = listOf(game),
            initialLineups = lineups,
            initialRecords = initialRecords
        )
    }

    private class FakeRepository(
        initialTeams: List<Team> = emptyList(),
        initialPlayers: List<Player> = emptyList(),
        initialGames: List<Game> = emptyList(),
        initialLineups: List<GameLineup> = emptyList(),
        initialRecords: List<PitchRecord> = emptyList()
    ) : DataRepository {
        private val _teams = MutableStateFlow(initialTeams)
        private val _players = MutableStateFlow(initialPlayers)
        private val _games = MutableStateFlow(initialGames)
        private val _lineups = MutableStateFlow(initialLineups)
        private val _pitchRecords = MutableStateFlow(initialRecords)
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
        override suspend fun insertPlayer(player: Player) {
            _players.value = _players.value.filterNot { it.id == player.id } + player
        }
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
