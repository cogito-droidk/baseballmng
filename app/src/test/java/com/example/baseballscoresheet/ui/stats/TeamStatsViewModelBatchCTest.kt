package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.CsvImportMode
import com.example.baseballscoresheet.data.CsvStatsImporter
import com.example.baseballscoresheet.data.DefaultDataRepository
import com.example.baseballscoresheet.data.InMemoryPracticeMigrationStore
import com.example.baseballscoresheet.data.ManualBatterLine
import com.example.baseballscoresheet.data.ManualPitcherLine
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.StatsGameTypeFilter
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

class TeamStatsViewModelBatchCTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private suspend fun setupRepoAndVm(dirName: String): Triple<DefaultDataRepository, TeamStatsViewModel, CoroutineScope> {
        val repo = DefaultDataRepository(
            baseDir = tempFolder.newFolder(dirName),
            migrationStore = InMemoryPracticeMigrationStore(version = 4)
        )
        repo.awaitInitialized()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val vm = TeamStatsViewModel(repo, scope)
        // uiState の初回エミッションを待つ
        vm.uiState.first { it.snapshot.myTeam != null }
        return Triple(repo, vm, scope)
    }

    @Test
    fun saveImportedCsvGames_battingAndPitchingAlone_useZeroGameCountOverride() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("batch_c_solo")
        try {
            val myTeamId = vm.uiState.value.snapshot.myTeam!!.id
            val p1 = Player(9001L, myTeamId, "打撃 太郎", "だげき", 51, "右投右打")
            val p2 = Player(9002L, myTeamId, "投球 次郎", "とうきゅう", 52, "右投右打")
            repo.insertPlayer(p1)
            repo.insertPlayer(p2)
            vm.uiState.first { state -> state.myPlayers.any { it.id == 9001L } }

            val batCsv = """
                日付,対戦相手,背番号,打席,安打
                2026-06-01,テスト相手A,51,4,2
            """.trimIndent()
            val batParsed = CsvStatsImporter.parse(batCsv, CsvImportMode.BATTING, listOf(p1, p2))
            vm.saveImportedCsvGames("2026-06-01", "テスト相手A", "", batParsed)

            val pitchCsv = """
                日付,対戦相手,背番号,投球回,投球数
                2026-06-02,テスト相手B,52,3.0,45
            """.trimIndent()
            val pitchParsed = CsvStatsImporter.parse(pitchCsv, CsvImportMode.PITCHING, listOf(p1, p2))
            vm.saveImportedCsvGames("2026-06-02", "テスト相手B", "", pitchParsed)

            val games = repo.games.first()
            val batGame = games.firstOrNull { it.date == "2026-06-01" }
            val pitchGame = games.firstOrNull { it.date == "2026-06-02" }
            assertNotNull(batGame)
            assertNotNull(pitchGame)
            assertEquals(0, batGame!!.manualStats?.gameCountOverride)
            assertEquals(0, pitchGame!!.manualStats?.gameCountOverride)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun saveImportedCsvGames_doubleHeader_createsTwoSeparateGames() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("batch_c_dh")
        try {
            val csv = """
                日付,対戦相手,得点,失点,メモ
                2026-07-10,ダブル相手,5,2,第1試合
                2026-07-10,ダブル相手,3,4,第2試合
            """.trimIndent()
            val parsed = CsvStatsImporter.parse(csv, CsvImportMode.GAME_RESULTS, emptyList())
            val count = vm.saveImportedCsvGames("2026-07-10", "ダブル相手", "", parsed)
            assertEquals(2, count)

            val dhGames = repo.games.first().filter { it.date == "2026-07-10" }
            assertEquals(2, dhGames.size)
            assertTrue(dhGames.any { it.manualStats?.myTeamScore == 5 && it.manualStats.opponentScore == 2 })
            assertTrue(dhGames.any { it.manualStats?.myTeamScore == 3 && it.manualStats.opponentScore == 4 })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun saveImportedCsvGames_and_saveImportedCsv_sumDuplicatePlayerRows() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("batch_c_dup")
        try {
            val myTeamId = vm.uiState.value.snapshot.myTeam!!.id
            val p1 = Player(9101L, myTeamId, "重複 打者", "じゅうふく", 61, "右投右打")
            val p2 = Player(9102L, myTeamId, "重複 投手", "じゅうふく", 62, "右投右打")
            repo.insertPlayer(p1)
            repo.insertPlayer(p2)

            // BATTING 重複行
            val batCsv = """
                日付,対戦相手,背番号,打席,安打,四球,得点,打点,犠打,犠飛
                2026-08-01,重複相手,61,3,1,1,1,0,0,0
                2026-08-01,重複相手,61,2,1,0,0,2,1,0
            """.trimIndent()
            val batParsed = CsvStatsImporter.parse(batCsv, CsvImportMode.BATTING, listOf(p1, p2))
            vm.saveImportedCsvGames("2026-08-01", "重複相手", "", batParsed)

            val batLine = repo.games.first().first { it.date == "2026-08-01" }.manualStats!!.batterLines
            assertEquals(1, batLine.size)
            assertEquals(5, batLine[0].pa)
            assertEquals(2, batLine[0].hits)
            assertEquals(1, batLine[0].walks)
            assertEquals(1, batLine[0].runs)
            assertEquals(2, batLine[0].rbi)
            assertEquals(1, batLine[0].sacHits)

            // PITCHING 重複行（片方 earnedRuns null、片方 1 -> 失点2 + 自責1 = 3）
            val pitchCsv = """
                日付,対戦相手,背番号,投球回,投球数,被安打,失点,自責点,奪三振
                2026-08-02,重複相手P,62,2.0,30,1,2,,3
                2026-08-02,重複相手P,62,1.1,20,2,1,1,2
            """.trimIndent()
            val pitchParsed = CsvStatsImporter.parse(pitchCsv, CsvImportMode.PITCHING, listOf(p1, p2))
            vm.saveImportedCsvGames("2026-08-02", "重複相手P", "", pitchParsed)

            val pitchLine = repo.games.first().first { it.date == "2026-08-02" }.manualStats!!.pitcherLines
            assertEquals(1, pitchLine.size)
            assertEquals(10, pitchLine[0].outsRecorded) // 6 + 4
            assertEquals(50, pitchLine[0].pitchCount)
            assertEquals(3, pitchLine[0].hitsAllowed)
            assertEquals(3, pitchLine[0].runsAllowed)
            assertEquals(3, pitchLine[0].earnedRuns) // (null ?: 2) + (1 ?: 1) = 3
            assertEquals(5, pitchLine[0].strikeouts)

            // PITCHING 両方 earnedRuns null -> null のまま
            val pitchNullCsv = """
                日付,対戦相手,背番号,投球回,失点,自責点
                2026-08-03,重複相手N,62,1.0,1,
                2026-08-03,重複相手N,62,1.0,0,
            """.trimIndent()
            val pitchNullParsed = CsvStatsImporter.parse(pitchNullCsv, CsvImportMode.PITCHING, listOf(p1, p2))
            vm.saveImportedCsv("2026-08-03", "重複NULL", 1, null, null, null, 0, 0, pitchNullParsed)
            val nullLine = repo.games.first().first { it.date == "2026-08-03" }.manualStats!!.pitcherLines
            assertEquals(1, nullLine.size)
            assertEquals(6, nullLine[0].outsRecorded)
            assertNull(nullLine[0].earnedRuns)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun saveManualGame_retainsBattersAndPitchersWithNonZeroDetailStats() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("batch_c_manual_filter")
        try {
            val batterWalkOnly = ManualBatterLine(playerId = 1L, pa = 0, walks = 1)
            val batterSacHitOnly = ManualBatterLine(playerId = 2L, pa = 0, sacHits = 1)
            val batterEmpty = ManualBatterLine(playerId = 3L)

            val pitcherWalkOnly = ManualPitcherLine(playerId = 10L, outsRecorded = 0, pitchCount = 0, walks = 1)
            val pitcherEmpty = ManualPitcherLine(playerId = 11L)

            val ok = vm.saveManualGame(
                date = "2026-09-01",
                opponentTeamId = null,
                newOpponentName = "フィルタ相手",
                myTeamScore = 1,
                opponentScore = 0,
                gameType = StatsGameTypeFilter.REGULAR,
                memo = "",
                batterLines = listOf(batterWalkOnly, batterSacHitOnly, batterEmpty),
                pitcherLines = listOf(pitcherWalkOnly, pitcherEmpty)
            )
            assertTrue(ok)

            val saved = repo.games.first().first { it.date == "2026-09-01" }.manualStats!!
            assertEquals(listOf(1L, 2L), saved.batterLines.map { it.playerId })
            assertEquals(listOf(10L), saved.pitcherLines.map { it.playerId })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun saveManualGame_createsVisibleOpponent_andSavesEndReason() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("batch_c_manual_visible_end")
        try {
            val ok = vm.saveManualGame(
                date = "2026-10-05",
                opponentTeamId = null,
                newOpponentName = "新規ビジターズ",
                newOpponentAbbr = "新規",
                myTeamScore = 10,
                opponentScore = 0,
                gameType = StatsGameTypeFilter.REGULAR,
                memo = "コールド勝ち",
                batterLines = emptyList(),
                pitcherLines = emptyList(),
                endReason = "点差コールド"
            )
            assertTrue(ok)

            val opponent = repo.teams.first().firstOrNull { it.name == "新規ビジターズ" }
            assertNotNull(opponent)
            assertEquals(false, opponent?.isHiddenFromPicker)

            val stateAfter = vm.uiState.first { s -> s.opponentTeams.any { it.name == "新規ビジターズ" } }
            assertTrue(stateAfter.opponentTeams.any { it.id == opponent?.id })

            val savedGame = repo.games.first().firstOrNull { it.date == "2026-10-05" }
            assertNotNull(savedGame)
            assertEquals("点差コールド", savedGame?.endReason)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun saveManualGame_withEditGameId_overwritesWithoutDuplicate_andPreservesSourceLabel() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("batch_c_manual_edit")
        try {
            val myTeamId = vm.uiState.value.snapshot.myTeam!!.id
            val p1 = Player(9201L, myTeamId, "編集 太郎", "へんしゅう", 71, "右投右打")
            repo.insertPlayer(p1)

            val csv = """
                日付,対戦相手,背番号,打席,安打
                2026-11-01,CSV相手,71,3,1
            """.trimIndent()
            val parsed = CsvStatsImporter.parse(csv, CsvImportMode.BATTING, listOf(p1))
            val importedCount = vm.saveImportedCsvGames("2026-11-01", "CSV相手", "秋季大会", parsed)
            assertEquals(1, importedCount)

            val original = repo.games.first().first { it.date == "2026-11-01" }
            assertEquals("csv_import", original.manualStats?.sourceLabel)
            val originalOpponentId = original.visitorTeamId

            val updatedOk = vm.saveManualGame(
                date = "2026-11-02",
                opponentTeamId = originalOpponentId,
                newOpponentName = "CSV相手",
                newOpponentAbbr = "CS変",
                myTeamScore = 6,
                opponentScore = 2,
                gameType = StatsGameTypeFilter.TEE_BALL,
                tournamentName = "秋季大会決勝",
                location = "市民球場",
                memo = "編集済みメモ",
                batterLines = listOf(ManualBatterLine(playerId = 9201L, pa = 4, singles = 2)),
                pitcherLines = emptyList(),
                endReason = "時間切れ",
                editGameId = original.id
            )
            assertTrue(updatedOk)

            val allGames = repo.games.first().filter { !it.isScoreSheetGame }
            assertEquals(1, allGames.size)
            val edited = allGames.first()
            assertEquals(original.id, edited.id)
            assertEquals("2026-11-02", edited.date)
            assertEquals(6, edited.manualStats?.myTeamScore)
            assertEquals(2, edited.manualStats?.opponentScore)
            assertEquals("csv_import", edited.manualStats?.sourceLabel)
            assertEquals("時間切れ", edited.endReason)
            assertEquals(true, edited.isTeeBall)
            assertEquals("秋季大会決勝", edited.tournamentName)
            assertEquals("市民球場", edited.location)
            assertEquals("編集済みメモ", edited.memo)

            val updatedTeam = repo.teams.first().first { it.id == originalOpponentId }
            assertEquals("CS変", updatedTeam.abbreviation)
        } finally {
            scope.cancel()
        }
    }
}
