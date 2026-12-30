package com.example.baseballscoresheet.data

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 全7 `*DataStore` における Write-First 永続化と、
 * 複数ファイル更新時の途中失敗ロールバックを検証する回帰テスト。
 */
class DataStoreWriteFirstTest {

    private inline fun withTempDir(block: (File) -> Unit) {
        val dir = Files.createTempDirectory("datastore_write_first_").toFile()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    /**
     * 対象 JSON ファイルと同名のディレクトリを配置することで
     * `JsonFileStore.writeTextAtomically` の置換を確実に失敗させる。
     */
    private fun blockFileWriteWithDirectory(dir: File, fileName: String): File {
        val target = File(dir, fileName)
        if (target.exists() && target.isFile) {
            target.delete()
        }
        target.mkdirs()
        File(target, "keep").writeText("locked")
        assertTrue("ディレクトリ化に失敗: $fileName", target.isDirectory)
        return target
    }

    @Test
    fun settingsDataStore_keepsPreviousStateOnWriteFailure() = runBlocking {
        withTempDir { dir ->
            val store = JsonFileStore(dir)
            val settingsStore = SettingsDataStore(store, Dispatchers.Unconfined)
            settingsStore.loadAll()
            val before = settingsStore.appSettings.value

            blockFileWriteWithDirectory(dir, "app_settings.json")
            settingsStore.updateThemeMode(ThemeMode.DARK)

            assertEquals(before, settingsStore.appSettings.value)
        }
    }

    @Test
    fun umpireDataStore_keepsPreviousStateOnWriteFailure_includingNullClear() = runBlocking {
        withTempDir { dir ->
            val store = JsonFileStore(dir)
            val umpireStore = UmpireDataStore(store, Dispatchers.Unconfined)
            val saved = UmpireSavedState(balls = 2, strikes = 1, outs = 1)
            assertTrue(umpireStore.saveUmpireState(saved))
            assertEquals(saved, umpireStore.umpireState.value)

            val history = UmpireGameHistory(id = 1L, recordedAt = 100L, title = "テスト")
            assertTrue(umpireStore.insertUmpireHistory(history))

            // ディレクトリ置換で save / clear / insert / delete の全書込を失敗させる
            blockFileWriteWithDirectory(dir, "umpire_state.json")
            blockFileWriteWithDirectory(dir, "umpire_histories.json")

            assertFalse(umpireStore.saveUmpireState(saved.copy(balls = 3)))
            assertEquals(saved, umpireStore.umpireState.value)

            assertFalse(umpireStore.clearUmpireState())
            assertNotNull(umpireStore.umpireState.value)

            assertFalse(umpireStore.insertUmpireHistory(UmpireGameHistory(id = 2L, recordedAt = 200L)))
            assertEquals(listOf(history), umpireStore.umpireHistories.value)

            assertFalse(umpireStore.deleteUmpireHistory(1L))
            assertEquals(listOf(history), umpireStore.umpireHistories.value)
        }
    }

    @Test
    fun attendanceDataStore_keepsPreviousStateOnWriteFailure() = runBlocking {
        withTempDir { dir ->
            val store = JsonFileStore(dir)
            val attendanceStore = AttendanceDataStore(store, Dispatchers.Unconfined)
            val initial = AttendanceRecord(id = 1L, teamId = 1L, date = "2026-05-01", title = "初回")
            attendanceStore.insertAttendanceRecord(initial) { null }
            assertEquals(1, attendanceStore.attendanceRecords.value.size)

            blockFileWriteWithDirectory(dir, "attendance_records.json")
            attendanceStore.insertAttendanceRecord(
                AttendanceRecord(id = 2L, teamId = 1L, date = "2026-05-02", title = "失敗予定")
            ) { null }
            attendanceStore.deleteAttendanceRecord(1L)
            val dup = attendanceStore.duplicateAttendanceRecord(1L, "2026-05-03")

            assertNull(dup)
            assertEquals(listOf(1L), attendanceStore.attendanceRecords.value.map { it.id })
        }
    }

    @Test
    fun practiceDataStore_keepsPreviousStateOnWriteFailure() = runBlocking {
        withTempDir { dir ->
            val store = JsonFileStore(dir)
            val practiceStore = PracticeDataStore(
                store = store,
                ioDispatcher = Dispatchers.Unconfined,
                migrationStore = InMemoryPracticeMigrationStore(version = 4)
            )
            val plan = PracticePlan(id = 1L, teamId = 1L, date = "2026-05-01", title = "練習A")
            practiceStore.insertPracticePlan(plan) { null }
            val note = DrillNote(id = 1L, title = "ドリルA", category = "打撃")
            assertTrue(practiceStore.insertDrillNote(note))

            blockFileWriteWithDirectory(dir, "practice_plans.json")
            blockFileWriteWithDirectory(dir, "drill_notes.json")

            practiceStore.insertPracticePlan(PracticePlan(id = 2L, teamId = 1L, date = "2026-05-02", title = "練習B")) { null }
            practiceStore.deletePracticePlan(1L)
            practiceStore.toggleDrillFavorite(1L)

            assertEquals(listOf(1L), practiceStore.practicePlans.value.map { it.id })
            assertFalse(practiceStore.drillNotes.value.first { it.id == 1L }.isFavorite)
        }
    }

    @Test
    fun gameDataStore_keepsStateAndRollsBackOnPartialFailureInDeleteGame() = runBlocking {
        withTempDir { dir ->
            val store = JsonFileStore(dir)
            val gameStore = GameDataStore(store, Dispatchers.Unconfined)
            val game = Game(id = 1L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 2L, location = "G", memo = "")
            val lineup = GameLineup(gameId = 1L, playerId = 10L, teamId = 1L, battingOrder = 1, position = "ピッチャー", isStarter = true)
            val pitch = PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000"
            )
            gameStore.insertGame(game) { null }
            gameStore.insertLineups(listOf(lineup), { emptyList() }, { emptyList() })
            gameStore.insertPitchRecord(pitch)
            val savedLineups = gameStore.lineups.value

            // pitch_records.json のみ失敗させ、games.json / lineups.json がロールバックされることを検証
            blockFileWriteWithDirectory(dir, "pitch_records.json")
            gameStore.deleteGame(1L)

            // StateFlow がすべて元通り
            assertEquals(listOf(1L), gameStore.games.value.map { it.id })
            assertEquals(savedLineups, gameStore.lineups.value)
            assertEquals(listOf(pitch), gameStore.pitchRecords.value)

            // ディスク上の games.json / lineups.json もロールバック済み
            assertEquals(listOf(1L), store.readList<Game>(File(dir, "games.json")).map { it.id })
            assertEquals(1, store.readList<GameLineup>(File(dir, "lineups.json")).size)
        }
    }

    @Test
    fun dispatchDataStore_keepsStateAndRollsBackOnPartialFailureInDeleteVehicle() = runBlocking {
        withTempDir { dir ->
            val store = JsonFileStore(dir)
            val dispatchStore = DispatchDataStore(store, Dispatchers.Unconfined)
            val vehicle = TeamVehicle(id = 1L, teamId = 1L, name = "1号車", normalCapacity = 4)
            dispatchStore.insertVehicle(vehicle, currentSeasonIdForTeam = { 10L }, syncCurrentSeason = true)
            assertEquals(1, dispatchStore.vehicles.value.size)
            assertEquals(1, dispatchStore.seasonVehicles.value.size)

            // season_vehicles.json のみ失敗させ、vehicles.json がロールバックされることを検証
            blockFileWriteWithDirectory(dir, "season_vehicles.json")
            dispatchStore.deleteVehicle(1L)

            assertEquals(listOf(1L), dispatchStore.vehicles.value.map { it.id })
            assertEquals(1, dispatchStore.seasonVehicles.value.size)
            assertEquals(listOf(1L), store.readList<TeamVehicle>(File(dir, "team_vehicles.json")).map { it.id })
        }
    }

    @Test
    fun teamDataStore_keepsStateAndRollsBackOnPartialFailureInDeletePlayer() = runBlocking {
        withTempDir { dir ->
            val store = JsonFileStore(dir)
            val dispatchStore = DispatchDataStore(store, Dispatchers.Unconfined)
            val teamStore = TeamDataStore(store, dispatchStore, Dispatchers.Unconfined)
            val team = Team(id = 1L, name = "テスト", abbreviation = "テ", isMyTeam = true)
            val player = Player(id = 10L, teamId = 1L, name = "山田", kana = "", defaultUniformNumber = 1, throwBat = "右投右打")
            teamStore.insertTeam(team)
            teamStore.insertPlayer(player)
            teamStore.ensureDefaultSeasonForMyTeam()
            assertEquals(1, teamStore.seasonPlayers.value.size)

            // season_players.json のみ失敗させ、players.json がロールバックされることを検証
            blockFileWriteWithDirectory(dir, "season_players.json")
            teamStore.deletePlayer(10L)

            assertEquals(listOf(10L), teamStore.players.value.map { it.id })
            assertEquals(1, teamStore.seasonPlayers.value.size)
            assertEquals(listOf(10L), store.readList<Player>(File(dir, "players.json")).map { it.id })
        }
    }

    @Test
    fun practiceDataStore_migrationDoesNotAdvanceVersionOnWriteFailure() = runBlocking {
        withTempDir { dir ->
            val store = JsonFileStore(dir)
            val migrationStore = InMemoryPracticeMigrationStore(version = 2)
            blockFileWriteWithDirectory(dir, "practice_presets.json")

            val practiceStore = PracticeDataStore(
                store = store,
                ioDispatcher = Dispatchers.Unconfined,
                migrationStore = migrationStore
            )
            practiceStore.loadAll()

            assertEquals(2, migrationStore.getVersion())
            assertTrue(practiceStore.practicePresets.value.isEmpty())
        }
    }

    @Test
    fun practiceDataStore_v3ToV4MigrationDoesNotAdvanceVersionOnTemplateWriteFailure() = runBlocking {
        withTempDir { dir ->
            val store = JsonFileStore(dir)
            val migrationStore = InMemoryPracticeMigrationStore(version = 3)
            blockFileWriteWithDirectory(dir, "rotation_station_templates.json")

            val practiceStore = PracticeDataStore(
                store = store,
                ioDispatcher = Dispatchers.Unconfined,
                migrationStore = migrationStore
            )
            practiceStore.loadAll()
            practiceStore.ensureDefaultsAndMigrations()

            assertEquals(3, migrationStore.getVersion())
            assertTrue(practiceStore.rotationStationTemplates.value.isEmpty())
        }
    }
}
