package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.AppBackupData
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.DrillNote
import com.example.baseballscoresheet.data.EraRunBasis
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GamePreset
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.LineupPlan
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PitcherStats
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.data.PracticePreset
import com.example.baseballscoresheet.data.RotationStationTemplate
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamRecordSummary
import com.example.baseballscoresheet.data.TeamStatsSnapshot
import com.example.baseballscoresheet.data.ThemeMode
import com.example.baseballscoresheet.data.UmpireGameHistory
import com.example.baseballscoresheet.data.UmpireSavedState
import com.example.baseballscoresheet.ui.stats.StatsImageExporter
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
class ScoreAuditBatchETest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // 1a. StatsCalculator: 選手交代は打席カウントを維持し、イニングチェンジのみリセットする
    @Test
    fun statsCalculator_substitutionPreservesAtBatCount_inningChangeResets() {
        val myTeam = Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)
        val oppTeam = Team(id = 2L, name = "相手チーム", abbreviation = "相", isMyTeam = false)
        val batter = Player(10L, myTeam.id, "打者1", "だしゃ", 1, "右投右打")
        val oppPitcher1 = Player(20L, oppTeam.id, "相手投手1", "あいて", 1, "右投右打")
        val oppPitcher2 = Player(21L, oppTeam.id, "相手投手2", "あいて", 2, "右投右打")
        val game = Game(
            id = 500L,
            date = "2026-08-10",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "市民球場",
            memo = "",
            isFinished = true
        )

        val records = listOf(
            // 1回裏（自チーム攻撃）: 2ストライクまで追い込まれる
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = false,
                batterId = batter.id, pitcherId = oppPitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = false,
                batterId = batter.id, pitcherId = oppPitcher1.id, pitchNumberInAtBat = 2,
                pitchResult = "ストライク", runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true
            ),
            // 打席途中の選手交代（相手投手交代）
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = false,
                batterId = batter.id, pitcherId = oppPitcher2.id, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultType = "その他", playResultDetail = "投手交代",
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false
            ),
            // 3球目で安打 -> 2ストライク後安打 かつ 打席球数3球として集計されるべき
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = false,
                batterId = batter.id, pitcherId = oppPitcher2.id, pitchNumberInAtBat = 3,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true,
                runnerMovements = listOf(RunnerMovement(batter.id, 0, 1))
            ),
            // イニングチェンジ
            PitchRecord(
                id = 5L, gameId = game.id, inning = 2, isTop = true,
                batterId = -1L, pitcherId = -1L, pitchNumberInAtBat = 0,
                pitchResult = "チェンジ", playResultType = "その他", playResultDetail = "攻守交代",
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_INNING_CHANGE, isPitchCounted = false
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter, oppPitcher1, oppPitcher2),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val batterStats = snap.batters.first { it.playerId == batter.id }
        assertEquals(1, batterStats.twoStrikeAb)
        assertEquals(1, batterStats.twoStrikeHits)
        assertEquals(3, batterStats.trackedPitchesSeen)
    }

    // 1b. StatsCalculator: 走塁イベントが pitchNumberInAtBat==1 でも投手の battersFaced / firstPitchStrikes に誤加算されない
    @Test
    fun statsCalculator_runnerEventDoesNotIncrementBattersFacedOrFirstPitchStrikes() {
        val myTeam = Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)
        val oppTeam = Team(id = 2L, name = "相手チーム", abbreviation = "相", isMyTeam = false)
        val myPitcher = Player(11L, myTeam.id, "自投手1", "じとうしゅ", 1, "右投右打")
        val oppBatter = Player(20L, oppTeam.id, "相手打者1", "あいて", 1, "右投右打")
        val game = Game(
            id = 501L,
            date = "2026-08-10",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "市民球場",
            memo = "",
            isFinished = true
        )

        val records = listOf(
            // 1回表（相手攻撃）: 1球目ストライクの打席イベント
            PitchRecord(
                id = 10L, gameId = game.id, inning = 1, isTop = true,
                batterId = oppBatter.id, pitcherId = myPitcher.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true,
                runnerMovements = listOf(RunnerMovement(oppBatter.id, 0, 1))
            ),
            // 投球数加算付きの走塁イベント（pitchNumberInAtBat = 1）
            PitchRecord(
                id = 11L, gameId = game.id, inning = 1, isTop = true,
                batterId = oppBatter.id, pitcherId = myPitcher.id, pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "暴投",
                runnerStatusBefore = "100", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = true,
                runnerMovements = listOf(RunnerMovement(oppBatter.id, 1, 2))
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(myPitcher, oppBatter),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val pitcherStats = snap.pitchers.first { it.playerId == myPitcher.id }
        assertEquals(1, pitcherStats.battersFaced)
        assertEquals(1, pitcherStats.firstPitchStrikes)
    }

    // 2a. ScoreEntryViewModel.recordPlayResult: 打撃妨害は errorFielder=2 デフォルトかつ isEarnedRun=false
    @Test
    fun scoreEntryViewModel_catcherInterferenceSetsDefaultErrorFielderAndUnearned() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        vm.recordPlayResult(
            PlayResultInput(
                category = PlayCategory.WALK_OTHER,
                detail = "打撃妨害",
                selectedFielders = emptyList(),
                batterDest = 1,
                isEarnedRun = true
            )
        )

        val recorded = vm.uiState.value.pitchRecords.last()
        assertEquals("打撃妨害", recorded.playResultDetail)
        assertEquals(2, recorded.errorFielder)
        assertFalse(recorded.isEarnedRun)

        collectJob.cancel()
    }

    // 2b. ScoreEntryViewModel: 随伴投球付き走塁イベントが1回の Undo/Redo で2件まとめて削除・復元される
    @Test
    fun scoreEntryViewModel_runnerEventWithAccompanyingPitch_undoesAndRedoesAsSingleEntry() = runTest(testDispatcher) {
        val repo = createSeededRepository()
        val vm = ScoreEntryViewModel(repo, gameId = 1L)
        val collectJob = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        // 先頭打者が単打で1塁に出塁
        vm.recordPlayResult(
            PlayResultInput(
                category = PlayCategory.HIT,
                detail = "単打",
                selectedFielders = listOf(8),
                batterDest = 1
            )
        )
        assertEquals(1, vm.uiState.value.pitchRecords.size)
        val runner1Id = vm.uiState.value.liveState.runner1!!

        // 随伴投球（ボール）付きで盗塁を記録 -> 2レコード（投球 + 走塁イベント）が追加される
        vm.recordRunnerEvent(
            RunnerEventInput(
                eventName = "盗塁",
                targetPlayerId = runner1Id,
                runner1Dest = 2,
                accompanyingPitch = "ボール"
            )
        )
        assertEquals(3, vm.uiState.value.pitchRecords.size)
        val accompanyingPitchRec = vm.uiState.value.pitchRecords[1]
        val runnerEventRec = vm.uiState.value.pitchRecords[2]
        assertEquals(PitchRecord.EVENT_PITCH, accompanyingPitchRec.eventType)
        assertEquals(PitchRecord.EVENT_RUNNER, runnerEventRec.eventType)

        // 1回の Undo で随伴投球と走塁イベントの2件がまとめて削除される
        vm.undoLastRecord()
        assertEquals(1, vm.uiState.value.pitchRecords.size)
        assertEquals("単打", vm.uiState.value.pitchRecords.first().playResultDetail)

        // 1回の Redo で2件とも元の順序で復元される
        vm.redoLastRecord()
        assertEquals(3, vm.uiState.value.pitchRecords.size)
        assertEquals(accompanyingPitchRec, vm.uiState.value.pitchRecords[1])
        assertEquals(runnerEventRec, vm.uiState.value.pitchRecords[2])

        collectJob.cancel()
    }

    // 3. ScoreStatsUtils.calculatePitcherStats: チェンジ・選手交代除外 & hitsAllowed の isPlateAppearance ガード
    @Test
    fun scoreStatsUtils_calculatePitcherStats_excludesChangeAndSubAndGuardsHitsAllowed() {
        val pitcherId = 2001L
        val records = listOf(
            // 選手交代・チェンジ（runsScored や isPitchCounted 等が誤設定されていても除外されること）
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 1001L, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultType = "安打", playResultDetail = "単打",
                runsScored = 1, runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = true
            ),
            PitchRecord(
                id = 2L, gameId = 1L, inning = 1, isTop = true,
                batterId = 1001L, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "チェンジ", playResultType = "安打", playResultDetail = "単打",
                runsScored = 2, runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_INNING_CHANGE, isPitchCounted = true
            ),
            // 打席完了ではない走塁イベントに playResultType="安打" が混入しても hitsAllowed に数えない
            PitchRecord(
                id = 3L, gameId = 1L, inning = 1, isTop = true,
                batterId = 1001L, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "100", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false
            ),
            // 正規の被安打
            PitchRecord(
                id = 4L, gameId = 1L, inning = 1, isTop = true,
                batterId = 1002L, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true
            )
        )

        val stats = ScoreStatsUtils.calculatePitcherStats(records, pitcherId = pitcherId)
        assertEquals(1, stats.totalPitches)
        assertEquals(1, stats.hitsAllowed)
        assertEquals(0, stats.runsAllowed)
    }

    // 4. StatsImageExporter: EraRunBasis.EARNED_RUNS のときサマリーと表が自責点表記になる
    @Test
    fun statsImageExporter_usesEarnedRunsNotationWhenEraRunBasisIsEarnedRuns() {
        val myTeam = Team(id = 1L, name = "テストチーム", abbreviation = "テ", isMyTeam = true)
        val pitcherEarned = PitcherStats(
            playerId = 11L,
            playerName = "佐藤 次郎",
            uniformNumber = 1,
            games = 2,
            outsRecorded = 15,
            pitchCount = 70,
            hitsAllowed = 4,
            runsAllowed = 5,
            earnedRuns = 2,
            strikeouts = 6,
            walks = 1,
            hbp = 0,
            baseInnings = 5,
            eraRunBasis = EraRunBasis.EARNED_RUNS
        )
        val snapEarned = TeamStatsSnapshot(
            myTeam = myTeam,
            filteredGameCount = 2,
            record = TeamRecordSummary(games = 2, wins = 1, losses = 1, draws = 0, runsScored = 6, runsAllowed = 5),
            teamBatting = BatterStats(playerId = 0L, playerName = "チーム合計", uniformNumber = -1),
            teamPitching = pitcherEarned,
            batters = emptyList(),
            pitchers = listOf(pitcherEarned)
        )

        val summaryRowsEarned = StatsImageExporter.buildTeamPitchingSummaryRows(pitcherEarned)
        assertTrue(
            "サマリーに『自責 2（失点 5）』が含まれるべき: $summaryRowsEarned",
            summaryRowsEarned.any { (_, v) -> v.contains("自責 2（失点 5）") }
        )

        val (headersEarned, rowsEarned) = StatsImageExporter.buildPitchingTableData(
            snapshot = snapEarned,
            anonymizeNames = false,
            customMetrics = emptyList()
        )
        assertTrue("ヘッダーに自責点表記があるべき: $headersEarned", headersEarned.any { it.contains("自責") })
        val earnedColIdx = headersEarned.indexOfFirst { it.contains("自責") }
        assertTrue(earnedColIdx >= 0)
        assertTrue(
            "自責点列の値に自責点(2)が反映されるべき: ${rowsEarned.first()[earnedColIdx]}",
            rowsEarned.first()[earnedColIdx].contains("2")
        )

        // RUNS_ALLOWED の場合は従来通り失点表記
        val pitcherRuns = pitcherEarned.copy(eraRunBasis = EraRunBasis.RUNS_ALLOWED)
        val snapRuns = snapEarned.copy(teamPitching = pitcherRuns, pitchers = listOf(pitcherRuns))
        val summaryRowsRuns = StatsImageExporter.buildTeamPitchingSummaryRows(pitcherRuns)
        assertFalse(summaryRowsRuns.any { (_, v) -> v.contains("自責") })
        val (headersRuns, rowsRuns) = StatsImageExporter.buildPitchingTableData(
            snapshot = snapRuns,
            anonymizeNames = false,
            customMetrics = emptyList()
        )
        val runsColIdx = headersRuns.indexOf("失点")
        assertTrue(runsColIdx >= 0)
        assertEquals("5", rowsRuns.first()[runsColIdx])
    }

    private fun createSeededRepository(): FakeBatchERepository {
        val visitor = Team(id = 1L, name = "ビジター", abbreviation = "ビ", isMyTeam = false)
        val home = Team(id = 2L, name = "ホーム", abbreviation = "ホ", isMyTeam = true)
        val positions = listOf(
            "ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード",
            "ショート", "レフト", "センター", "ライト"
        )
        val visitorPlayers = (1..9).map { idx ->
            Player(id = 100L + idx, teamId = visitor.id, name = "ビジター$idx", kana = "", defaultUniformNumber = idx, throwBat = "右投右打")
        }
        val homePlayers = (1..9).map { idx ->
            Player(id = 200L + idx, teamId = home.id, name = "ホーム$idx", kana = "", defaultUniformNumber = idx, throwBat = "右投右打")
        }
        val game = Game(
            id = 1L,
            date = "2026-08-10",
            homeTeamId = home.id,
            visitorTeamId = visitor.id,
            location = "市民球場",
            memo = "",
            isFinished = false
        )
        val lineups = visitorPlayers.mapIndexed { idx, p ->
            GameLineup(gameId = game.id, playerId = p.id, teamId = visitor.id, battingOrder = idx + 1, position = positions[idx], isStarter = true)
        } + homePlayers.mapIndexed { idx, p ->
            GameLineup(gameId = game.id, playerId = p.id, teamId = home.id, battingOrder = idx + 1, position = positions[idx], isStarter = true)
        }
        return FakeBatchERepository(
            initialTeams = listOf(visitor, home),
            initialPlayers = visitorPlayers + homePlayers,
            initialGames = listOf(game),
            initialLineups = lineups
        )
    }

    private class FakeBatchERepository(
        initialTeams: List<Team>,
        initialPlayers: List<Player>,
        initialGames: List<Game>,
        initialLineups: List<GameLineup>
    ) : DataRepository {
        private val _teams = MutableStateFlow(initialTeams)
        private val _players = MutableStateFlow(initialPlayers)
        private val _games = MutableStateFlow(initialGames)
        private val _lineups = MutableStateFlow(initialLineups)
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
