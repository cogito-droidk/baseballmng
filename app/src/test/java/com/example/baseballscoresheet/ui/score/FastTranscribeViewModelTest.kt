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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FastTranscribeViewModelTest {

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
    fun undoAfterAdjustPreviousAtBat_restoresNormalizedFollowingRecords() = runTest(testDispatcher) {
        val game = Game(
            id = 1L, date = "2026-10-01",
            homeTeamId = 2L, visitorTeamId = 1L, location = "球場", memo = ""
        )
        val visitor = Team(1L, "先攻", "先", isMyTeam = true)
        val home = Team(2L, "後攻", "後", isMyTeam = false)
        val players = listOf(
            Player(101L, 1L, "打1", "", 1, "右投右打"),
            Player(102L, 1L, "打2", "", 2, "右投右打"),
            Player(201L, 2L, "投1", "", 1, "右投右打")
        )
        val lineups = listOf(
            GameLineup(1L, 101L, 1L, 1, "センター", isStarter = true),
            GameLineup(1L, 102L, 1L, 2, "レフト", isStarter = true),
            GameLineup(1L, 201L, 2L, 1, "ピッチャー", isStarter = true)
        )
        val r1 = PitchRecord(
            id = 10L, gameId = 1L, inning = 1, isTop = true,
            batterId = 101L, pitcherId = 201L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            outsBefore = 0, outsRecorded = 0,
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            battingOrder = 1, eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(RunnerMovement(101L, 0, 1))
        )
        val r2Original = PitchRecord(
            id = 11L, gameId = 1L, inning = 1, isTop = true,
            batterId = 102L, pitcherId = 201L, pitchNumberInAtBat = 1,
            pitchResult = "ボール", playResultType = null, playResultDetail = FastTranscribeEngine.PITCH_SUPPLEMENT_DETAIL,
            outsBefore = 0, outsRecorded = 0,
            runnerStatusBefore = "100", runnerStatusAfter = "100",
            battingOrder = 2, eventType = PitchRecord.EVENT_PITCH
        )
        val repo = MinimalFakeRepository(
            teams = listOf(visitor, home),
            players = players,
            games = listOf(game),
            lineups = lineups,
            pitchRecords = listOf(r1, r2Original)
        )
        val vm = FastTranscribeViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        vm.adjustPreviousAtBat(FastTranscribeAdvanceAdjustKind.EXTRA_BASE)
        val afterAdjust = repo.pitchRecords.value.find { it.id == 11L }
        assertEquals("010", afterAdjust?.runnerStatusBefore)

        vm.undo()
        val afterUndoR1 = repo.pitchRecords.value.find { it.id == 10L }
        val afterUndoR2 = repo.pitchRecords.value.find { it.id == 11L }
        assertEquals("100", afterUndoR1?.runnerStatusAfter)
        assertEquals("100", afterUndoR2?.runnerStatusBefore)
        assertEquals("100", afterUndoR2?.runnerStatusAfter)

        collectJob.cancel()
    }

    @Test
    fun undoWithEmptyStack_deletesLastRecordAndNormalizesHalfInning() = runTest(testDispatcher) {
        val game = Game(
            id = 2L, date = "2026-10-01",
            homeTeamId = 2L, visitorTeamId = 1L, location = "球場", memo = ""
        )
        val visitor = Team(1L, "先攻", "先", isMyTeam = true)
        val home = Team(2L, "後攻", "後", isMyTeam = false)
        val players = listOf(
            Player(101L, 1L, "打1", "", 1, "右投右打"),
            Player(102L, 1L, "打2", "", 2, "右投右打"),
            Player(201L, 2L, "投1", "", 1, "右投右打")
        )
        val lineups = listOf(
            GameLineup(2L, 101L, 1L, 1, "センター", isStarter = true),
            GameLineup(2L, 102L, 1L, 2, "レフト", isStarter = true),
            GameLineup(2L, 201L, 2L, 1, "ピッチャー", isStarter = true)
        )
        val r1 = PitchRecord(
            id = 20L, gameId = 2L, inning = 1, isTop = true,
            batterId = 101L, pitcherId = 201L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            outsBefore = 0, outsRecorded = 0,
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            battingOrder = 1, eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(RunnerMovement(101L, 0, 1))
        )
        // あえて runnerStatusBefore がズレた状態のレコード（正規化で "100" に修正されるべき）
        val r2Drifted = PitchRecord(
            id = 21L, gameId = 2L, inning = 1, isTop = true,
            batterId = 102L, pitcherId = 201L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
            outsBefore = 0, outsRecorded = 1,
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            battingOrder = 2, eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(RunnerMovement(102L, 0, 0, isOut = true, outCount = 1))
        )
        val r3Last = PitchRecord(
            id = 22L, gameId = 2L, inning = 1, isTop = true,
            batterId = 102L, pitcherId = 201L, pitchNumberInAtBat = 1,
            pitchResult = "ボール", playResultType = null, playResultDetail = null,
            outsBefore = 1, outsRecorded = 0,
            runnerStatusBefore = "100", runnerStatusAfter = "100",
            battingOrder = 2, eventType = PitchRecord.EVENT_PITCH
        )
        val repo = MinimalFakeRepository(
            teams = listOf(visitor, home),
            players = players,
            games = listOf(game),
            lineups = lineups,
            pitchRecords = listOf(r1, r2Drifted, r3Last)
        )
        val vm = FastTranscribeViewModel(repo, gameId = 2L)
        val collectJob = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        vm.undo()

        assertEquals(2, repo.pitchRecords.value.size)
        val normalizedR2 = repo.pitchRecords.value.find { it.id == 21L }
        assertEquals("100", normalizedR2?.runnerStatusBefore)

        collectJob.cancel()
    }

    @Test
    fun undoWithEmptyStack_invokesOnResultCallback() = runTest(testDispatcher) {
        val game = Game(
            id = 3L, date = "2026-10-01",
            homeTeamId = 2L, visitorTeamId = 1L, location = "球場", memo = ""
        )
        val visitor = Team(1L, "先攻", "先", isMyTeam = true)
        val home = Team(2L, "後攻", "後", isMyTeam = false)
        val players = listOf(
            Player(101L, 1L, "打1", "", 1, "右投右打"),
            Player(201L, 2L, "投1", "", 1, "右投右打")
        )
        val lineups = listOf(
            GameLineup(3L, 101L, 1L, 1, "センター", isStarter = true),
            GameLineup(3L, 201L, 2L, 1, "ピッチャー", isStarter = true)
        )
        val rec = PitchRecord(
            id = 30L, gameId = 3L, inning = 1, isTop = true,
            batterId = 101L, pitcherId = 201L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "100",
            battingOrder = 1, eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(RunnerMovement(101L, 0, 1))
        )
        val repo = MinimalFakeRepository(
            teams = listOf(visitor, home),
            players = players,
            games = listOf(game),
            lineups = lineups,
            pitchRecords = listOf(rec)
        )
        val vm = FastTranscribeViewModel(repo, gameId = 3L)
        val collectJob = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        var callbackMsg: String? = null
        vm.undo { msg -> callbackMsg = msg }
        assertEquals("直前の操作を取り消しました", callbackMsg)

        collectJob.cancel()
    }

    @Test
    fun deletePitchRecord_guardsSubstitutionEvent() = runTest(testDispatcher) {
        val game = Game(
            id = 4L, date = "2026-10-01",
            homeTeamId = 2L, visitorTeamId = 1L, location = "球場", memo = ""
        )
        val visitor = Team(1L, "先攻", "先", isMyTeam = true)
        val home = Team(2L, "後攻", "後", isMyTeam = false)
        val subRec = PitchRecord(
            id = 40L, gameId = 4L, inning = 1, isTop = true,
            batterId = 101L, pitcherId = 201L, pitchNumberInAtBat = 0,
            pitchResult = "選手交代", playResultDetail = "代打",
            outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "000",
            battingOrder = 1, eventType = PitchRecord.EVENT_SUBSTITUTION
        )
        val repo = MinimalFakeRepository(
            teams = listOf(visitor, home),
            players = listOf(Player(101L, 1L, "打1", "", 1, "右投右打"), Player(201L, 2L, "投1", "", 1, "右投右打")),
            games = listOf(game),
            lineups = listOf(
                GameLineup(4L, 101L, 1L, 1, "センター", isStarter = true),
                GameLineup(4L, 201L, 2L, 1, "ピッチャー", isStarter = true)
            ),
            pitchRecords = listOf(subRec)
        )
        val vm = FastTranscribeViewModel(repo, gameId = 4L)
        val collectJob = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        vm.deletePitchRecord(subRec)
        assertEquals(1, repo.pitchRecords.value.size)

        collectJob.cancel()
    }

    @Test
    fun deletePitchRecord_andFallbackUndo_alsoDeletePrecedingUnfinishedPitches() = runTest(testDispatcher) {
        val game = Game(
            id = 5L, date = "2026-10-01",
            homeTeamId = 2L, visitorTeamId = 1L, location = "球場", memo = ""
        )
        val visitor = Team(1L, "先攻", "先", isMyTeam = true)
        val home = Team(2L, "後攻", "後", isMyTeam = false)
        val p1 = PitchRecord(
            id = 50L, gameId = 5L, inning = 1, isTop = true,
            batterId = 101L, pitcherId = 201L, pitchNumberInAtBat = 1,
            pitchResult = "ボール", playResultType = null, playResultDetail = null,
            outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "000",
            battingOrder = 1, eventType = PitchRecord.EVENT_PITCH
        )
        val atBat = PitchRecord(
            id = 51L, gameId = 5L, inning = 1, isTop = true,
            batterId = 101L, pitcherId = 201L, pitchNumberInAtBat = 2,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "100",
            battingOrder = 1, eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(RunnerMovement(101L, 0, 1))
        )
        val repo = MinimalFakeRepository(
            teams = listOf(visitor, home),
            players = listOf(Player(101L, 1L, "打1", "", 1, "右投右打"), Player(201L, 2L, "投1", "", 1, "右投右打")),
            games = listOf(game),
            lineups = listOf(
                GameLineup(5L, 101L, 1L, 1, "センター", isStarter = true),
                GameLineup(5L, 201L, 2L, 1, "ピッチャー", isStarter = true)
            ),
            pitchRecords = listOf(p1, atBat)
        )
        val vm = FastTranscribeViewModel(repo, gameId = 5L)
        val collectJob = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        vm.deletePitchRecord(atBat)
        assertEquals(0, repo.pitchRecords.value.size)

        // フォールバック undo でも同様
        repo.insertPitchRecord(p1)
        repo.insertPitchRecord(atBat)
        vm.undo()
        assertEquals(0, repo.pitchRecords.value.size)

        collectJob.cancel()
    }

    @Test
    fun applyTieBreaker_blocksDuplicateOrWhenRunnersOrOutsExist() = runTest(testDispatcher) {
        val game = Game(
            id = 6L, date = "2026-10-01",
            homeTeamId = 2L, visitorTeamId = 1L, location = "球場", memo = ""
        )
        val visitor = Team(1L, "先攻", "先", isMyTeam = true)
        val home = Team(2L, "後攻", "後", isMyTeam = false)
        val players = listOf(
            Player(101L, 1L, "打1", "", 1, "右投右打"),
            Player(102L, 1L, "打2", "", 2, "右投右打"),
            Player(103L, 1L, "打3", "", 3, "右投右打"),
            Player(201L, 2L, "投1", "", 1, "右投右打")
        )
        val lineups = listOf(
            GameLineup(6L, 101L, 1L, 1, "センター", isStarter = true),
            GameLineup(6L, 102L, 1L, 2, "レフト", isStarter = true),
            GameLineup(6L, 103L, 1L, 3, "ライト", isStarter = true),
            GameLineup(6L, 201L, 2L, 1, "ピッチャー", isStarter = true)
        )
        val repo = MinimalFakeRepository(
            teams = listOf(visitor, home),
            players = players,
            games = listOf(game),
            lineups = lineups,
            pitchRecords = emptyList()
        )
        val vm = FastTranscribeViewModel(repo, gameId = 6L)
        val collectJob = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        var blockedMsg: String? = null
        // 1回目は無死・無走者のため成功
        vm.applyTieBreaker(FastTranscribeTieBreakerMode.NO_OUT_12, onBlocked = { blockedMsg = it })
        assertEquals(1, repo.pitchRecords.value.size)
        assertEquals(null, blockedMsg)

        // 2回目は走者存在または重複でブロック
        vm.applyTieBreaker(FastTranscribeTieBreakerMode.NO_OUT_12, onBlocked = { blockedMsg = it })
        assertEquals(1, repo.pitchRecords.value.size)
        assertEquals(true, blockedMsg != null)

        // アウトがある状態もブロック
        val outRec = PitchRecord(
            id = 99L, gameId = 6L, inning = 2, isTop = true,
            batterId = 101L, pitcherId = 201L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
            outsBefore = 0, outsRecorded = 1, runnerStatusBefore = "000", runnerStatusAfter = "000",
            battingOrder = 1, eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(RunnerMovement(101L, 0, 0, isOut = true))
        )
        val repo2 = MinimalFakeRepository(
            teams = listOf(visitor, home),
            players = players,
            games = listOf(game),
            lineups = lineups,
            pitchRecords = listOf(outRec)
        )
        val vm2 = FastTranscribeViewModel(repo2, gameId = 6L)
        val collectJob2 = backgroundScope.launch(testDispatcher) { vm2.uiState.collect() }
        var outBlockedMsg: String? = null
        vm2.applyTieBreaker(FastTranscribeTieBreakerMode.NO_OUT_12, onBlocked = { outBlockedMsg = it })
        assertEquals(1, repo2.pitchRecords.value.size)
        assertEquals("タイブレーク配置は無死のときのみ適用できます", outBlockedMsg)

        collectJob.cancel()
        collectJob2.cancel()
    }

    @Test
    fun init_clearsStaleEndMetadata_andFinishGamePersistsEndReason() = runTest(testDispatcher) {
        val visitor = Team(1L, "先攻", "先", isMyTeam = true)
        val home = Team(2L, "後攻", "後", isMyTeam = false)
        val players = listOf(
            Player(101L, 1L, "打1", "", 1, "右投右打"),
            Player(201L, 2L, "投1", "", 1, "右投右打")
        )
        val lineups = listOf(
            GameLineup(77L, 101L, 1L, 1, "センター", isStarter = true),
            GameLineup(77L, 201L, 2L, 1, "ピッチャー", isStarter = true)
        )
        val staleUnfinishedGame = Game(
            id = 77L,
            homeTeamId = home.id,
            visitorTeamId = visitor.id,
            date = "2026-07-01",
            location = "",
            memo = "",
            isFinished = false,
            endTime = "11:30",
            endReason = "コールド"
        )
        val repo = MinimalFakeRepository(
            teams = listOf(visitor, home),
            players = players,
            games = listOf(staleUnfinishedGame),
            lineups = lineups,
            pitchRecords = emptyList()
        )
        val vm = FastTranscribeViewModel(repo, gameId = 77L)
        val collectJob = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }
        testDispatcher.scheduler.advanceUntilIdle()

        val afterInit = repo.games.value.first { it.id == 77L }
        assertEquals("", afterInit.endTime)
        assertEquals("", afterInit.endReason)

        var finishedId: Long? = null
        vm.finishGame(endReason = "  時間切れ  ", onFinished = { finishedId = it })
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(77L, finishedId)
        val afterFinish = repo.games.value.first { it.id == 77L }
        assertTrue(afterFinish.isFinished)
        assertEquals("時間切れ", afterFinish.endReason)
        assertTrue(afterFinish.endTime.isNotBlank())

        collectJob.cancel()
    }

    private class MinimalFakeRepository(
        teams: List<Team>,
        players: List<Player>,
        games: List<Game>,
        lineups: List<GameLineup>,
        pitchRecords: List<PitchRecord>
    ) : DataRepository {
        private val _teams = MutableStateFlow(teams)
        private val _players = MutableStateFlow(players)
        private val _games = MutableStateFlow(games)
        private val _lineups = MutableStateFlow(lineups)
        private val _substitutions = MutableStateFlow<List<GameSubstitution>>(emptyList())
        private val _pitchRecords = MutableStateFlow(pitchRecords)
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
            _games.value = (_games.value.filterNot { it.id == game.id } + game).sortedBy { it.id }
        }
        override suspend fun deleteGame(gameId: Long) {}
        override suspend fun insertLineups(lineups: List<GameLineup>) { _lineups.value = lineups }
        override suspend fun insertTeamLineups(gameId: Long, teamId: Long, teamLineups: List<GameLineup>) {}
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
