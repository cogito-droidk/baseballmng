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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScoreEntryUndoRedoTest {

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
    fun undoAndRedo_restoresDeletedRecordAndUpdatesFlags() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) {
            vm.uiState.collect()
        }

        assertFalse(vm.uiState.value.canUndo)
        assertFalse(vm.uiState.value.canRedo)

        vm.recordPitch("ボール")
        assertEquals(1, vm.uiState.value.pitchRecords.size)
        assertTrue(vm.uiState.value.canUndo)
        assertFalse(vm.uiState.value.canRedo)
        val recorded = vm.uiState.value.pitchRecords.first()

        // Undo で末尾レコードが削除され、Redo 可能になる
        vm.undoLastRecord()
        assertTrue(vm.uiState.value.pitchRecords.isEmpty())
        assertFalse(vm.uiState.value.canUndo)
        assertTrue(vm.uiState.value.canRedo)

        // Redo で削除前のレコードがそのまま復元される
        vm.redoLastRecord()
        assertEquals(1, vm.uiState.value.pitchRecords.size)
        assertEquals(recorded, vm.uiState.value.pitchRecords.first())
        assertTrue(vm.uiState.value.canUndo)
        assertFalse(vm.uiState.value.canRedo)

        collectJob.cancel()
    }

    @Test
    fun rapidRecordPitch_producesUniqueRecordIds() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) {
            vm.uiState.collect()
        }

        repeat(5) { vm.recordPitch("ボール") }
        val ids = vm.uiState.value.pitchRecords.map { it.id }
        assertEquals(ids.size, ids.toSet().size)

        collectJob.cancel()
    }

    @Test
    fun newInputAfterUndo_clearsRedoStack() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) {
            vm.uiState.collect()
        }

        vm.recordPitch("ボール")
        vm.recordPitch("ストライク")
        assertEquals(2, vm.uiState.value.pitchRecords.size)

        // 1つ Undo して Redo 可能状態にする
        vm.undoLastRecord()
        assertEquals(1, vm.uiState.value.pitchRecords.size)
        assertTrue(vm.uiState.value.canRedo)

        // 新しい投球を記録すると Redo スタックがクリアされる
        vm.recordPitch("ファウル")
        assertEquals(2, vm.uiState.value.pitchRecords.size)
        assertEquals("ファウル", vm.uiState.value.pitchRecords.last().pitchResult)
        assertFalse(vm.uiState.value.canRedo)

        // Redo を呼んでも何も復元されない
        vm.redoLastRecord()
        assertEquals(2, vm.uiState.value.pitchRecords.size)
        assertEquals("ファウル", vm.uiState.value.pitchRecords.last().pitchResult)

        collectJob.cancel()
    }

    @Test
    fun multipleUndoAndRedo_restoresRecordsInLifoOrder() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) {
            vm.uiState.collect()
        }

        vm.recordPitch("ボール")
        vm.recordPitch("ストライク")
        val first = vm.uiState.value.pitchRecords[0]
        val second = vm.uiState.value.pitchRecords[1]

        vm.undoLastRecord()
        vm.undoLastRecord()
        assertTrue(vm.uiState.value.pitchRecords.isEmpty())
        assertTrue(vm.uiState.value.canRedo)

        vm.redoLastRecord()
        assertEquals(listOf(first), vm.uiState.value.pitchRecords)
        assertTrue(vm.uiState.value.canRedo)

        vm.redoLastRecord()
        assertEquals(listOf(first, second), vm.uiState.value.pitchRecords)
        assertFalse(vm.uiState.value.canRedo)

        collectJob.cancel()
    }

    @Test
    fun substituteBatter_undoAndRedoRestoresLineupsAndSubstitutions() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) {
            vm.uiState.collect()
        }

        val initialLineups = vm.uiState.value.lineups
        assertEquals(101L, vm.uiState.value.currentBatter?.id)
        assertTrue(vm.uiState.value.substitutions.isEmpty())

        vm.substituteBatter(benchPlayerId = 102L)
        assertEquals(102L, vm.uiState.value.currentBatter?.id)
        assertEquals(1, vm.uiState.value.substitutions.size)
        assertEquals("代打", vm.uiState.value.substitutions.first().type)
        assertEquals(1, vm.uiState.value.pitchRecords.size)

        // Undo で打者・ラインナップ・交代履歴・投球記録すべてが元に戻る
        vm.undoLastRecord()
        assertEquals(101L, vm.uiState.value.currentBatter?.id)
        assertEquals(initialLineups, vm.uiState.value.lineups)
        assertTrue(vm.uiState.value.substitutions.isEmpty())
        assertTrue(vm.uiState.value.pitchRecords.isEmpty())
        assertTrue(vm.uiState.value.canRedo)

        // Redo で代打状態がすべて再適用される
        vm.redoLastRecord()
        assertEquals(102L, vm.uiState.value.currentBatter?.id)
        assertEquals(1, vm.uiState.value.substitutions.size)
        assertEquals(102L, vm.uiState.value.substitutions.first().inPlayerId)
        assertEquals(1, vm.uiState.value.pitchRecords.size)
        assertFalse(vm.uiState.value.canRedo)

        collectJob.cancel()
    }

    @Test
    fun substitutePitcher_undoAndRedoRestoresLineupsAndSubstitutions() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) {
            vm.uiState.collect()
        }

        val initialLineups = vm.uiState.value.lineups
        assertEquals(201L, vm.uiState.value.currentPitcher?.id)

        vm.substitutePitcher(candidatePlayerId = 202L)
        assertEquals(202L, vm.uiState.value.currentPitcher?.id)
        assertEquals(1, vm.uiState.value.substitutions.size)
        assertEquals("投手交代", vm.uiState.value.substitutions.first().type)

        vm.undoLastRecord()
        assertEquals(201L, vm.uiState.value.currentPitcher?.id)
        assertEquals(initialLineups, vm.uiState.value.lineups)
        assertTrue(vm.uiState.value.substitutions.isEmpty())

        vm.redoLastRecord()
        assertEquals(202L, vm.uiState.value.currentPitcher?.id)
        assertEquals(1, vm.uiState.value.substitutions.size)

        collectJob.cancel()
    }

    @Test
    fun addPlayerAndSubstitute_undoAndRedoRestoresLineupsAndSubstitutions() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) {
            vm.uiState.collect()
        }

        val initialLineups = vm.uiState.value.lineups
        vm.addPlayerAndSubstitute(
            teamId = 10L,
            name = "助っ人",
            uniformNumber = 99,
            substituteRole = "BATTER"
        )
        val newBatterId = vm.uiState.value.currentBatter?.id
        assertTrue(newBatterId != null && newBatterId != 101L)
        assertEquals(1, vm.uiState.value.substitutions.size)

        vm.undoLastRecord()
        assertEquals(101L, vm.uiState.value.currentBatter?.id)
        assertEquals(initialLineups, vm.uiState.value.lineups)
        assertTrue(vm.uiState.value.substitutions.isEmpty())

        vm.redoLastRecord()
        assertEquals(newBatterId, vm.uiState.value.currentBatter?.id)
        assertEquals(1, vm.uiState.value.substitutions.size)

        collectJob.cancel()
    }

    @Test
    fun undoAndRedo_cappedAtMaxUndoStepsWithoutDeletingOlderGameRecords() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) {
            vm.uiState.collect()
        }

        val totalRecords = ScoreEntryViewModel.MAX_UNDO_STEPS + 5
        repeat(totalRecords) {
            vm.recordPitch("ファウル")
        }
        assertEquals(totalRecords, vm.uiState.value.pitchRecords.size)
        assertTrue(vm.uiState.value.canUndo)

        // 最大20手までは巻き戻せる
        repeat(ScoreEntryViewModel.MAX_UNDO_STEPS) {
            assertTrue(vm.uiState.value.canUndo)
            vm.undoLastRecord()
        }
        assertEquals(5, vm.uiState.value.pitchRecords.size)
        assertFalse(vm.uiState.value.canUndo)
        assertTrue(vm.uiState.value.canRedo)

        // 21手目の Undo は無視され、試合本体の残り5レコードは保持される
        vm.undoLastRecord()
        assertEquals(5, vm.uiState.value.pitchRecords.size)

        // 20手分 Redo で全25レコードが復元される
        repeat(ScoreEntryViewModel.MAX_UNDO_STEPS) {
            assertTrue(vm.uiState.value.canRedo)
            vm.redoLastRecord()
        }
        assertEquals(totalRecords, vm.uiState.value.pitchRecords.size)
        assertFalse(vm.uiState.value.canRedo)
        assertTrue(vm.uiState.value.canUndo)

        collectJob.cancel()
    }

    @Test
    fun updatePitchRecordDetails_undoAndRedoRestoresBeforeAndAfterWithoutDeletingRecord() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) {
            vm.uiState.collect()
        }

        vm.recordPitch("ボール")
        vm.recordPitch("ストライク")
        assertEquals(2, vm.uiState.value.pitchRecords.size)

        val beforeFirst = vm.uiState.value.pitchRecords[0]
        val second = vm.uiState.value.pitchRecords[1]

        // 過去プレー（1件目）のメモと保留状態を修正
        vm.updatePitchRecordDetails(
            record = beforeFirst,
            selectedFielders = emptyList(),
            memo = "確認メモ",
            isPending = true
        )

        val afterEdit = vm.uiState.value.pitchRecords[0]
        assertEquals(2, vm.uiState.value.pitchRecords.size)
        assertEquals("確認メモ", afterEdit.memo)
        assertTrue(afterEdit.isPending)
        assertEquals(second, vm.uiState.value.pitchRecords[1])

        // Undo で修正前のレコード内容に復元され、レコード自体は削除されない
        vm.undoLastRecord()
        assertEquals(2, vm.uiState.value.pitchRecords.size)
        assertEquals(beforeFirst, vm.uiState.value.pitchRecords[0])
        assertFalse(vm.uiState.value.pitchRecords[0].isPending)
        assertEquals("", vm.uiState.value.pitchRecords[0].memo)
        assertEquals(second, vm.uiState.value.pitchRecords[1])
        assertTrue(vm.uiState.value.canRedo)

        // Redo で修正後の内容に戻る
        vm.redoLastRecord()
        assertEquals(2, vm.uiState.value.pitchRecords.size)
        assertEquals(afterEdit, vm.uiState.value.pitchRecords[0])
        assertEquals("確認メモ", vm.uiState.value.pitchRecords[0].memo)
        assertTrue(vm.uiState.value.pitchRecords[0].isPending)
        assertEquals(second, vm.uiState.value.pitchRecords[1])
        assertFalse(vm.uiState.value.canRedo)

        collectJob.cancel()
    }

    private fun createSeededRepository(): FakeScoreDataRepository {
        val visitorTeam = Team(id = 10L, name = "ビジターズ", abbreviation = "ビジ")
        val homeTeam = Team(id = 20L, name = "ホームズ", abbreviation = "ホー")
        val batter = Player(
            id = 101L,
            teamId = 10L,
            name = "山田",
            kana = "やまだ",
            defaultUniformNumber = 1,
            throwBat = "右投右打"
        )
        val benchBatter = Player(
            id = 102L,
            teamId = 10L,
            name = "田中",
            kana = "たなか",
            defaultUniformNumber = 12,
            throwBat = "左投左打"
        )
        val pitcher = Player(
            id = 201L,
            teamId = 20L,
            name = "佐藤",
            kana = "さとう",
            defaultUniformNumber = 18,
            throwBat = "右投右打"
        )
        val reliefPitcher = Player(
            id = 202L,
            teamId = 20L,
            name = "鈴木",
            kana = "すずき",
            defaultUniformNumber = 19,
            throwBat = "右投右打"
        )
        val game = Game(
            id = 1L,
            date = "2026-12-14",
            visitorTeamId = 10L,
            homeTeamId = 20L,
            location = "",
            memo = ""
        )
        val lineups = listOf(
            GameLineup(
                gameId = 1L,
                teamId = 10L,
                playerId = 101L,
                battingOrder = 1,
                position = "センター",
                uniformNumber = 1,
                isStarter = true
            ),
            GameLineup(
                gameId = 1L,
                teamId = 20L,
                playerId = 201L,
                battingOrder = 1,
                position = "ピッチャー",
                uniformNumber = 18,
                isStarter = true
            )
        )
        return FakeScoreDataRepository(
            initialTeams = listOf(visitorTeam, homeTeam),
            initialPlayers = listOf(batter, benchBatter, pitcher, reliefPitcher),
            initialGames = listOf(game),
            initialLineups = lineups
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
        override suspend fun insertPlayer(player: Player) {
            _players.value = _players.value.filterNot { it.id == player.id } + player
        }
        override suspend fun deletePlayer(playerId: Long) {}
        override suspend fun insertGame(game: Game) {}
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

    @Test
    fun resumedGameWithExistingRecords_startsWithCanUndoFalse() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        repo.insertPitchRecord(
            PitchRecord(
                id = 99L,
                gameId = 1L,
                inning = 1,
                isTop = true,
                batterId = 101L,
                pitcherId = 201L,
                pitchNumberInAtBat = 0,
                pitchResult = "選手交代",
                playResultType = "その他",
                playResultDetail = "投手交代",
                runnerStatusBefore = "000",
                runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_SUBSTITUTION
            )
        )
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) {
            vm.uiState.collect()
        }
        assertFalse(vm.uiState.value.canUndo)
        vm.undoLastRecord()
        assertEquals(1, vm.uiState.value.pitchRecords.size)
        collectJob.cancel()
    }
}
