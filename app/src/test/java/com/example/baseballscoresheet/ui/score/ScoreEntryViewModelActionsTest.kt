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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScoreEntryViewModelActionsTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createSeededVm(): Pair<FakeActionsRepository, ScoreEntryViewModel> {
        val visitor = Team(id = 5010L, name = "先攻チーム", abbreviation = "先攻", isMyTeam = true)
        val home = Team(id = 5020L, name = "後攻チーム", abbreviation = "後攻", isMyTeam = false)
        val positions = listOf(
            "センター", "ショート", "ファースト", "キャッチャー",
            "サード", "レフト", "ライト", "セカンド", "ピッチャー"
        )
        val players = mutableListOf<Player>()
        val lineups = mutableListOf<GameLineup>()
        for (i in 1..9) {
            val vp = Player(5100L + i, 5010L, "先攻$i", "", i, "右投右打", positions[i - 1])
            val hp = Player(5200L + i, 5020L, "後攻$i", "", i, "右投右打", positions[i - 1])
            players.add(vp)
            players.add(hp)
            lineups.add(GameLineup(5001L, vp.id, 5010L, i, positions[i - 1], isStarter = true, uniformNumber = i))
            lineups.add(GameLineup(5001L, hp.id, 5020L, i, positions[i - 1], isStarter = true, uniformNumber = i))
        }
        players.add(Player(5199L, 5010L, "先攻控え", "", 99, "右投右打", "控え"))
        players.add(Player(5299L, 5020L, "後攻控え", "", 99, "右投右打", "控え"))

        val game = Game(
            id = 5001L,
            date = "2026-12-20",
            visitorTeamId = 5010L,
            homeTeamId = 5020L,
            location = "市民球場",
            memo = ""
        )
        val repo = FakeActionsRepository(
            initialTeams = listOf(visitor, home),
            initialPlayers = players,
            initialGames = listOf(game),
            initialLineups = lineups
        )
        return repo to ScoreEntryViewModel(repo, gameId = 5001L)
    }

    @Test
    fun recordOverCountContinuePitch_enforcesCountGuardAndContinuesAtBat() = runTest(testDispatcher) {
        val (_, vm) = createSeededVm()
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        // 0-0 ではボール・ストライクともにガードされる
        vm.recordOverCountContinuePitch("ボール")
        vm.recordOverCountContinuePitch("ストライク")
        assertTrue(vm.uiState.value.pitchRecords.isEmpty())

        // 3ボールにしてから4ボール目続行を記録
        repeat(3) { vm.recordPitch("ボール") }
        assertEquals(3, vm.uiState.value.liveState.balls)
        vm.recordOverCountContinuePitch("ボール")
        val after4thBall = vm.uiState.value
        assertEquals(4, after4thBall.pitchRecords.size)
        assertTrue(after4thBall.pitchRecords.last().isOverCountContinue)
        assertEquals(1, after4thBall.currentBattingOrderNumber)

        // 2ストライクにしてから3ストライク目続行を記録
        repeat(2) { vm.recordPitch("ストライク", PitchRecord.PITCH_SUB_CALLED) }
        vm.recordOverCountContinuePitch("ストライク", PitchRecord.PITCH_SUB_SWING)
        val lastRec = vm.uiState.value.pitchRecords.last()
        assertTrue(lastRec.isOverCountContinue)
        assertEquals(PitchRecord.PITCH_SUB_SWING, lastRec.pitchSubType)
        assertEquals(1, vm.uiState.value.currentBattingOrderNumber)

        // 想定外 pitchResult は無視
        val countBefore = vm.uiState.value.pitchRecords.size
        vm.recordOverCountContinuePitch("ファウル")
        assertEquals(countBefore, vm.uiState.value.pitchRecords.size)

        job.cancel()
    }

    @Test
    fun recordQuickWalkOrHbp_computesForcedAdvancesRbiAndPitchCount() = runTest(testDispatcher) {
        val (_, vm) = createSeededVm()
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        // 無走者で死球 → 1塁出塁、投球数+1
        vm.recordQuickWalkOrHbp("死球")
        assertEquals(5101L, vm.uiState.value.liveState.runner1)
        assertEquals(1, vm.uiState.value.homeCurrentPitcherCount)

        // 1塁走者ありで申告敬遠 → 1・2塁、投球数は増えない
        vm.recordQuickWalkOrHbp("申告敬遠")
        assertEquals(5102L, vm.uiState.value.liveState.runner1)
        assertEquals(5101L, vm.uiState.value.liveState.runner2)
        assertEquals(1, vm.uiState.value.homeCurrentPitcherCount)

        // 1・2塁で四球 → 満塁、得点0
        vm.recordQuickWalkOrHbp("四球")
        assertEquals(5103L, vm.uiState.value.liveState.runner1)
        assertEquals(5102L, vm.uiState.value.liveState.runner2)
        assertEquals(5101L, vm.uiState.value.liveState.runner3)
        assertEquals(0, vm.uiState.value.liveState.visitorTotalRuns)

        // 満塁で四球 → 押し出し1点・RBI=1
        vm.recordQuickWalkOrHbp("四球")
        assertEquals(1, vm.uiState.value.liveState.visitorTotalRuns)
        val forcedWalk = vm.uiState.value.pitchRecords.last()
        assertEquals(1, forcedWalk.rbi)
        assertEquals(1, forcedWalk.runsScored)

        job.cancel()
    }

    @Test
    fun recordPickoffAttempt_guardsEmptyBaseAndDoesNotCountPitch() = runTest(testDispatcher) {
        val (_, vm) = createSeededVm()
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        // 走者不在の1塁牽制は無視
        vm.recordPickoffAttempt(1)
        assertTrue(vm.uiState.value.pitchRecords.isEmpty())

        // 1塁に出塁させてから牽制
        vm.recordQuickWalkOrHbp("四球")
        val pitchesBefore = vm.uiState.value.homeCurrentPitcherCount

        // 走者不在の2塁・不正塁番号(4)は無視
        vm.recordPickoffAttempt(2)
        vm.recordPickoffAttempt(4)
        assertEquals(1, vm.uiState.value.pitchRecords.size)

        // 1塁牽制を記録
        vm.recordPickoffAttempt(1)
        assertEquals(2, vm.uiState.value.pitchRecords.size)
        val rec = vm.uiState.value.pitchRecords.last()
        assertEquals("1塁牽制", rec.playResultDetail)
        assertFalse(rec.isPitchCounted)
        assertEquals(pitchesBefore, vm.uiState.value.homeCurrentPitcherCount)
        assertEquals(5101L, vm.uiState.value.liveState.runner1)

        job.cancel()
    }

    @Test
    fun recordManualChange_switchesHalfInningAndResetsOutsAndRunners() = runTest(testDispatcher) {
        val (_, vm) = createSeededVm()
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        vm.recordQuickWalkOrHbp("四球")
        assertTrue(vm.uiState.value.liveState.isTop)
        assertEquals(1, vm.uiState.value.liveState.inning)
        assertNotNull(vm.uiState.value.liveState.runner1)

        // 1回表 → 1回裏
        vm.recordManualChange()
        assertFalse(vm.uiState.value.liveState.isTop)
        assertEquals(1, vm.uiState.value.liveState.inning)
        assertEquals(0, vm.uiState.value.liveState.outs)
        assertNull(vm.uiState.value.liveState.runner1)

        // 1回裏 → 2回表
        vm.recordManualChange()
        assertTrue(vm.uiState.value.liveState.isTop)
        assertEquals(2, vm.uiState.value.liveState.inning)

        job.cancel()
    }

    @Test
    fun substituteRunner_replacesRunnerAndSupportsUndoRedo() = runTest(testDispatcher) {
        val (_, vm) = createSeededVm()
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        vm.recordQuickWalkOrHbp("四球")
        assertEquals(5101L, vm.uiState.value.liveState.runner1)

        vm.substituteRunner(baseNumber = 1, benchPlayerId = 5199L)
        assertEquals(5199L, vm.uiState.value.liveState.runner1)
        assertEquals(1, vm.uiState.value.substitutions.size)
        assertEquals("代走", vm.uiState.value.substitutions.first().type)

        // Undo で元の1塁走者へ戻る
        vm.undoLastRecord()
        assertEquals(5101L, vm.uiState.value.liveState.runner1)
        assertTrue(vm.uiState.value.substitutions.isEmpty())

        // Redo で代走が再適用される
        vm.redoLastRecord()
        assertEquals(5199L, vm.uiState.value.liveState.runner1)
        assertEquals(1, vm.uiState.value.substitutions.size)

        job.cancel()
    }

    @Test
    fun recordFoulFlyDropError_continuesAtBatCountsPitchAndAddsDefenseError() = runTest(testDispatcher) {
        val (_, vm) = createSeededVm()
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        vm.recordFoulFlyDropError(errorFielder = 3, memo = "  一塁ファウルフライ落球  ")
        val state = vm.uiState.value
        val rec = state.pitchRecords.last()
        assertEquals("ファウル", rec.pitchResult)
        assertEquals("エラー", rec.playResultType)
        assertEquals("ファウル落球エラー", rec.playResultDetail)
        assertEquals(3, rec.errorFielder)
        assertEquals("一塁ファウルフライ落球", rec.memo)
        assertTrue(rec.isPitchCounted)
        assertEquals(1, state.currentBattingOrderNumber)
        assertEquals(1, state.homeCurrentPitcherCount)
        assertEquals(1, state.liveState.homeTeamStats.errors)

        // 不正な野手番号(0)は捕手(2)へフォールバックする
        vm.recordFoulFlyDropError(errorFielder = 0)
        assertEquals(2, vm.uiState.value.pitchRecords.last().errorFielder)

        job.cancel()
    }

    @Test
    fun quickEditPlayer_updateTeamPlayer_and_addBenchOrSubstituteRoles() = runTest(testDispatcher) {
        val (repo, vm) = createSeededVm()
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        val p1 = repo.players.value.first { it.id == 5101L } // センター
        // 空白名は元名を維持し、守備位置をショート(5102L)と交換する
        vm.quickEditPlayer(player = p1, newName = "   ", newUniformNumber = 77, newPosition = "ショート")
        assertEquals("先攻1", repo.players.value.first { it.id == 5101L }.name)
        assertEquals(77, repo.players.value.first { it.id == 5101L }.defaultUniformNumber)
        assertEquals("ショート", vm.uiState.value.lineups.first { it.playerId == 5101L }.position)
        assertEquals("センター", vm.uiState.value.lineups.first { it.playerId == 5102L }.position)

        // updateTeamPlayer で名前・背番号更新
        vm.updateTeamPlayer(repo.players.value.first { it.id == 5102L }, "  改名選手  ", 88)
        val updated2 = repo.players.value.first { it.id == 5102L }
        assertEquals("改名選手", updated2.name)
        assertEquals(88, updated2.defaultUniformNumber)

        // addBenchPlayerForTeam（BENCH_ONLY）は交代履歴を増やさない（quickEditPlayerの守備変更1件のみ）
        val beforeCount = repo.players.value.count { it.teamId == 5010L }
        val beforeSubCount = vm.uiState.value.substitutions.size
        assertEquals(1, beforeSubCount)
        assertEquals("守備変更", vm.uiState.value.substitutions.first().type)
        vm.addBenchPlayerForTeam(teamId = 5010L, name = "新規控え", uniformNumber = 55, isTemporaryTeam = false)
        assertEquals(beforeCount + 1, repo.players.value.count { it.teamId == 5010L })
        assertEquals(beforeSubCount, vm.uiState.value.substitutions.size)

        // addPlayerAndSubstitute(BATTER)
        vm.addPlayerAndSubstitute(teamId = 5010L, name = "新規代打", uniformNumber = 56, substituteRole = "BATTER")
        assertEquals("新規代打", vm.uiState.value.currentBatter?.name)
        assertTrue(vm.uiState.value.substitutions.any { it.type == "代打" })

        // 出塁後に addPlayerAndSubstitute(RUNNER_1)
        vm.recordQuickWalkOrHbp("四球")
        vm.addPlayerAndSubstitute(teamId = 5010L, name = "新規代走", uniformNumber = 57, substituteRole = "RUNNER_1")
        val runner1Id = vm.uiState.value.liveState.runner1
        assertEquals("新規代走", repo.players.value.firstOrNull { it.id == runner1Id }?.name)
        assertTrue(vm.uiState.value.substitutions.any { it.type == "代走" })

        job.cancel()
    }

    @Test
    fun updateGameTime_and_finishGame_updateGameEntityAndInvokeCallback() = runTest(testDispatcher) {
        val (repo, vm) = createSeededVm()
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        vm.updateGameTime("09:00", "11:00")
        val timedGame = repo.games.value.first { it.id == 5001L }
        assertEquals("09:00", timedGame.startTime)
        assertEquals("11:00", timedGame.scheduledEndTime)

        var callbackCalled = false
        vm.finishGame(endReason = "  時間切れコールド  ") {
            callbackCalled = true
        }
        assertTrue(callbackCalled)
        val finishedGame = repo.games.value.first { it.id == 5001L }
        assertTrue(finishedGame.isFinished)
        assertEquals("時間切れコールド", finishedGame.endReason)
        assertTrue(finishedGame.endTime.isNotBlank())

        job.cancel()
    }

    @Test
    fun recordRunnerEvent_blockedAccompanyingPitchAtFullCount_doesNotCountPitch() = runTest(testDispatcher) {
        val (_, vm) = createSeededVm()
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        // 1番を四球で出塁
        vm.recordQuickWalkOrHbp("四球")
        val runnerId = vm.uiState.value.liveState.runner1 ?: error("runner1 should exist")

        // 2番に3ボール2ストライクを記録
        repeat(3) { vm.recordPitch("ボール") }
        repeat(2) { vm.recordPitch("ストライク") }
        val pitchesBefore = vm.uiState.value.liveState.pitcherStatsMap[5209L]?.pitchCount ?: 0

        // 3B/2S 状態で同時投球(ボール)付き盗塁を記録 → ブロックされ投球数が増えないこと
        vm.recordRunnerEvent(
            RunnerEventInput(
                eventName = "盗塁",
                targetPlayerId = runnerId,
                runner1Dest = 2,
                accompanyingPitch = "ボール",
                addPitchCount = true
            )
        )
        val lastRec = vm.uiState.value.pitchRecords.last()
        assertFalse(lastRec.isPitchCounted)
        assertEquals(pitchesBefore, vm.uiState.value.liveState.pitcherStatsMap[5209L]?.pitchCount)

        job.cancel()
    }

    @Test
    fun updateLocalRules_updatesDurationAndScheduledEndTimeAtomically_andPersistsChangeRules() = runTest(testDispatcher) {
        val (repo, vm) = createSeededVm()
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        vm.updateGameTime("09:00", "10:30")
        vm.updateLocalRules(durationMinutes = 75)
        val afterDuration = repo.games.value.first { it.id == 5001L }
        assertEquals(75, afterDuration.durationMinutes)
        assertEquals("10:15", afterDuration.scheduledEndTime)

        vm.updateLocalRules(changeRuleRunsLimit = 4, batterAroundChangeEnabled = true)
        val afterRules = repo.games.value.first { it.id == 5001L }
        assertEquals(4, afterRules.changeRuleRunsLimit)
        assertEquals(4, afterRules.effectiveChangeRuleRunsLimit)
        assertFalse(afterRules.changeRule5RunsEnabled)
        assertTrue(afterRules.batterAroundChangeEnabled)

        vm.updateLocalRules(clearChangeRuleRunsLimit = true, batterAroundChangeEnabled = false)
        val afterClear = repo.games.value.first { it.id == 5001L }
        assertEquals(null, afterClear.changeRuleRunsLimit)
        assertEquals(null, afterClear.effectiveChangeRuleRunsLimit)
        assertFalse(afterClear.changeRule5RunsEnabled)
        assertFalse(afterClear.batterAroundChangeEnabled)

        job.cancel()
    }

    @Test
    fun finishGame_calledTwice_invokesOnFinishedOnce() = runTest {
        val (repo, vm) = createSeededVm()
        val job = launch { vm.uiState.collect() }

        var finishedCount = 0
        vm.finishGame(endReason = "通常終了") { finishedCount++ }
        vm.finishGame(endReason = "二重呼び出し") { finishedCount++ }

        assertEquals(1, finishedCount)
        assertTrue(repo.games.value.first().isFinished)
        assertEquals("通常終了", repo.games.value.first().endReason)

        job.cancel()
    }

    @Test
    fun recordManualChange_at30thInningBottom_blocksAdvanceTo31() = runTest {
        val (repo, vm) = createSeededVm()
        val job = launch { vm.uiState.collect() }

        val gameId = repo.games.value.first().id
        val seed30Bottom = PitchRecord(
            id = 1L,
            gameId = gameId,
            inning = 30,
            isTop = false,
            batterId = 6010L,
            pitcherId = 6020L,
            pitchNumberInAtBat = 0,
            pitchResult = "チェンジ",
            playResultType = "その他",
            playResultDetail = "攻守交代",
            runnerStatusBefore = "000",
            runnerStatusAfter = "000",
            runsScored = 0,
            outsBefore = 0,
            eventType = PitchRecord.EVENT_INNING_CHANGE,
            isPitchCounted = false
        )
        repo.insertPitchRecord(seed30Bottom)
        vm.recordManualChange()

        assertEquals(1, repo.pitchRecords.value.size)
        assertEquals(30, repo.pitchRecords.value.first().inning)

        job.cancel()
    }

    private class FakeActionsRepository(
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
        override suspend fun insertPlayer(player: Player) {
            _players.value = _players.value.filterNot { it.id == player.id } + player
        }
        override suspend fun deletePlayer(playerId: Long) {}
        override suspend fun insertGame(game: Game) {
            _games.value = _games.value.filterNot { it.id == game.id } + game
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
