package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.detail.ScorebookConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 過去バージョン JSON フィクスチャとの互換性、および欠損・参照不整合・極端値を含む
 * 異常系 JSON に対するクラッシュ耐性を検証する回帰テスト。
 */
class BackupCompatibilityAndResilienceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        ScorebookConfig.resetToDefault()
    }

    private data class StoreBundle(
        val teamStore: TeamDataStore,
        val gameStore: GameDataStore,
        val practiceStore: PracticeDataStore,
        val attendanceStore: AttendanceDataStore,
        val dispatchStore: DispatchDataStore,
        val umpireStore: UmpireDataStore,
        val settingsStore: SettingsDataStore,
        val coordinator: BackupCoordinator
    )

    private fun createBundle(folderName: String): StoreBundle {
        val dir = tempFolder.newFolder(folderName)
        val jsonStore = JsonFileStore(dir)
        val io = Dispatchers.Unconfined
        val dispatchStore = DispatchDataStore(jsonStore, io)
        val teamStore = TeamDataStore(jsonStore, dispatchStore, io)
        val gameStore = GameDataStore(jsonStore, io)
        val practiceStore = PracticeDataStore(jsonStore, InMemoryPracticeMigrationStore(), io)
        val attendanceStore = AttendanceDataStore(jsonStore, io)
        val umpireStore = UmpireDataStore(jsonStore, io)
        val settingsStore = SettingsDataStore(jsonStore, io)
        val coordinator = BackupCoordinator(
            teamStore = teamStore,
            gameStore = gameStore,
            practiceStore = practiceStore,
            attendanceStore = attendanceStore,
            dispatchStore = dispatchStore,
            umpireStore = umpireStore,
            settingsStore = settingsStore,
            ioDispatcher = io
        )
        return StoreBundle(
            teamStore = teamStore,
            gameStore = gameStore,
            practiceStore = practiceStore,
            attendanceStore = attendanceStore,
            dispatchStore = dispatchStore,
            umpireStore = umpireStore,
            settingsStore = settingsStore,
            coordinator = coordinator
        )
    }

    private fun loadFixture(resourcePath: String): String {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(resourcePath)) {
            "Test fixture not found: $resourcePath"
        }
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Test
    fun legacyV1MinimalFixture_decodesRestoresAndCalculatesStatsWithoutError() = runBlocking {
        val rawJson = loadFixture("backup/legacy_v1_minimal.json")
        val decoded = BackupCodec.decode(rawJson)
        assertNotNull("legacy_v1_minimal.json must decode successfully", decoded)
        val backup = requireNotNull(decoded)

        // 欠損フィールドは安全なデフォルトに補完される
        assertEquals(ThemeMode.DARK, backup.appSettings.themeMode)
        assertEquals(7, backup.appSettings.defaultSheetInnings)
        assertEquals(ScoreInputMode.STANDARD, backup.appSettings.scoreInputMode)
        assertEquals(ScorebookSymbols(), backup.appSettings.scorebookSymbols)
        assertNull(backup.planLineups)

        val bundle = createBundle("legacy_v1_restore")
        assertTrue(bundle.coordinator.importAllData(backup))
        assertEquals(2, bundle.teamStore.teams.value.size)
        assertEquals(3, bundle.teamStore.players.value.size)
        assertEquals(1, bundle.gameStore.games.value.size)
        assertEquals(3, bundle.gameStore.pitchRecords.value.size)

        val stats = StatsCalculator.calculate(
            teams = bundle.teamStore.teams.value,
            players = bundle.teamStore.players.value,
            games = bundle.gameStore.games.value,
            pitchRecords = bundle.gameStore.pitchRecords.value,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        assertEquals(1, stats.record.games)
        assertEquals(1, stats.record.wins)
        assertEquals(1, stats.record.runsScored)
        assertEquals(0, stats.record.runsAllowed)

        val yamada = stats.batters.first { it.playerId == 10L }
        assertEquals(1, yamada.pa)
        assertEquals(1, yamada.hits)
        assertEquals(1, yamada.doubles)

        val sato = stats.batters.first { it.playerId == 11L }
        assertEquals(1, sato.pa)
        assertEquals(1, sato.hits)
        assertEquals(1, sato.singles)

        val pitcher = stats.pitchers.first { it.playerId == 10L }
        assertEquals(1, pitcher.outsRecorded)
        assertEquals(1, pitcher.strikeouts)
    }

    @Test
    fun currentV1FullFixture_roundTripsThroughCoordinatorAndCalculatesMixedScoreAndManualStats() = runBlocking {
        val rawJson = loadFixture("backup/current_v1_full.json")
        val decoded = requireNotNull(BackupCodec.decode(rawJson))

        val bundle = createBundle("current_v1_restore")
        assertTrue(bundle.coordinator.importAllData(decoded))

        val stats = StatsCalculator.calculate(
            teams = bundle.teamStore.teams.value,
            players = bundle.teamStore.players.value,
            games = bundle.gameStore.games.value,
            pitchRecords = bundle.gameStore.pitchRecords.value,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        assertEquals(2, stats.record.games)
        assertEquals(2, stats.record.wins)
        assertEquals(6, stats.record.runsScored)
        assertEquals(2, stats.record.runsAllowed)

        val yamada = stats.batters.first { it.playerId == 10L }
        // 試合200: 1四球(PA=1), 試合201(単独): PA=3, 単打1, 二塁打1, 四球1
        assertEquals(4, yamada.pa)
        assertEquals(2, yamada.hits)
        assertEquals(2, yamada.walks)

        val satoPitcher = stats.pitchers.first { it.playerId == 11L }
        // 試合200: 1アウト・1K・2球, 試合201(単独): 15アウト・6K・70球
        assertEquals(16, satoPitcher.outsRecorded)
        assertEquals(7, satoPitcher.strikeouts)
        assertEquals(72, satoPitcher.pitchCount)

        // 再エクスポート → 再デコードで主要件数・設定が維持される
        val reEncoded = bundle.coordinator.exportSelectedData(BackupCategory.entries.toSet())
        val reDecoded = requireNotNull(BackupCodec.decode(reEncoded))
        assertEquals(decoded.teams.size, reDecoded.teams.size)
        assertEquals(decoded.players.size, reDecoded.players.size)
        assertEquals(decoded.games.size, reDecoded.games.size)
        assertEquals(decoded.pitchRecords.size, reDecoded.pitchRecords.size)
        assertEquals(decoded.appSettings.themeColor, reDecoded.appSettings.themeColor)
    }

    @Test
    fun corruptedAndMalformedJsonInputs_areSafelyRejectedWithoutThrowing() {
        val invalidPayloads = listOf(
            "",
            "   ",
            "{",
            "[]",
            "null",
            "\"just a string\"",
            """{"formatVersion": 0}""",
            """{"formatVersion": -5}""",
            """{"formatVersion": ${AppBackupData.CURRENT_FORMAT_VERSION + 10}}""",
            """{"formatVersion": "not_an_int"}""",
            """{"formatVersion": 1, "teams": "not_a_list"}""",
            // 必須フィールド（runnerStatusBefore / runnerStatusAfter）欠損の PitchRecord は安全に拒否される
            """{"formatVersion": 1, "pitchRecords": [{"id": 1, "gameId": 1, "inning": 1, "isTop": true, "batterId": 1, "pitcherId": 2, "pitchNumberInAtBat": 1, "pitchResult": "ボール"}]}"""
        )
        for (payload in invalidPayloads) {
            assertNull("Expected null for invalid payload: $payload", BackupCodec.decode(payload))
        }
        // coerceInputValues = true により未知の Enum 値は既定値へ安全にフォールバックされる
        val coerced = BackupCodec.decode("""{"formatVersion": 1, "appSettings": {"themeMode": "INVALID_ENUM_VALUE"}}""")
        assertNotNull(coerced)
    }

    @Test
    fun unknownFieldsAndMissingOptionalSections_decodeAndRestoreSafely() = runBlocking {
        val jsonWithUnknowns = """
            {
              "formatVersion": 1,
              "exportedAt": 1766600000000,
              "unknownFutureRootField": {"nested": [1, 2, 3]},
              "appSettings": {
                "themeMode": "SYSTEM",
                "unknownSettingFlag": true
              },
              "teams": [
                {
                  "id": 1,
                  "name": "未知フィールド耐性チーム",
                  "abbreviation": "耐性",
                  "isMyTeam": true,
                  "legacyRemovedField": "ignored"
                }
              ]
            }
        """.trimIndent()

        val decoded = BackupCodec.decode(jsonWithUnknowns)
        assertNotNull("Unknown fields should be ignored by BackupCodec", decoded)
        val bundle = createBundle("unknown_fields_restore")
        assertTrue(bundle.coordinator.importAllData(requireNotNull(decoded)))
        assertEquals("未知フィールド耐性チーム", bundle.teamStore.teams.value.single().name)
    }

    @Test
    fun danglingIdsAndExtremeValues_doNotCrashRestoreOrStatsCalculation() = runBlocking {
        val extremeJson = """
            {
              "formatVersion": 1,
              "exportedAt": 1766600000000,
              "appSettings": {
                "defaultSheetInnings": -999,
                "statsQualifiedPaFactor": -50.0,
                "statsQualifiedInningsFactor": 9999.0
              },
              "teams": [
                {
                  "id": 1,
                  "name": "自チーム",
                  "abbreviation": "自",
                  "isMyTeam": true
                }
              ],
              "players": [],
              "games": [
                {
                  "id": 500,
                  "date": "2026-06-01",
                  "homeTeamId": 1,
                  "visitorTeamId": 99999,
                  "location": "",
                  "memo": "",
                  "isFinished": true
                },
                {
                  "id": 501,
                  "date": "invalid-date",
                  "homeTeamId": 88888,
                  "visitorTeamId": 77777,
                  "location": "",
                  "memo": "",
                  "isFinished": true
                }
              ],
              "lineups": [
                {
                  "gameId": 99999,
                  "teamId": 99999,
                  "playerId": 99999,
                  "battingOrder": -1,
                  "position": "",
                  "isStarter": true
                }
              ],
              "pitchRecords": [
                {
                  "id": 9001,
                  "gameId": 500,
                  "inning": 0,
                  "isTop": true,
                  "batterId": 99991,
                  "pitcherId": 99992,
                  "pitchNumberInAtBat": -5,
                  "pitchResult": "インプレイ",
                  "playResultType": "安打",
                  "playResultDetail": "単打",
                  "runnerStatusBefore": "INVALID",
                  "runnerStatusAfter": "",
                  "runsScored": -3,
                  "rbiCount": -1
                },
                {
                  "id": 9002,
                  "gameId": 99999,
                  "inning": 999,
                  "isTop": false,
                  "batterId": -10,
                  "pitcherId": -20,
                  "pitchNumberInAtBat": 9999,
                  "pitchResult": "不明な球種",
                  "playResultType": "未知の結果",
                  "playResultDetail": "未知の詳細",
                  "runnerStatusBefore": "",
                  "runnerStatusAfter": "",
                  "runsScored": 100
                }
              ]
            }
        """.trimIndent()

        val decoded = requireNotNull(BackupCodec.decode(extremeJson))
        val bundle = createBundle("extreme_values_restore")
        assertTrue(bundle.coordinator.importAllData(decoded))

        // 極端なシート回数は ScorebookConfig 適用時に安全範囲へクランプされる
        assertTrue(ScorebookConfig.defaultSheetInnings in 1..15)

        // 存在しない選手ID・チームID・試合ID・異常数値が混在しても StatsCalculator がクラッシュしない
        val stats = StatsCalculator.calculate(
            teams = bundle.teamStore.teams.value,
            players = bundle.teamStore.players.value,
            games = bundle.gameStore.games.value,
            pitchRecords = bundle.gameStore.pitchRecords.value,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        assertNotNull(stats)
        assertFalse(stats.record.games < 0)
    }

    @Test
    fun backupCodec_rejectsObjectsWithoutFormatVersion() {
        assertNull(BackupCodec.decode("{}"))
        assertNull(BackupCodec.decode("""{"hello":"world"}"""))
        assertNull(BackupCodec.decode("""{"game":{"id":1},"lineups":[]}"""))
        assertNull(BackupCodec.decode("""{"formatVersion":"1"}"""))
        assertNull(BackupCodec.decode("""{"formatVersion":999}"""))
    }

    @Test
    fun backupCodec_roundTripWithBomAndUnknownKeys() {
        val original = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            teams = listOf(Team(id = 1L, name = "テストチーム", abbreviation = "テスト", isMyTeam = true)),
            players = listOf(
                Player(id = 10L, teamId = 1L, name = "太郎", kana = "たろう", defaultUniformNumber = 1, throwBat = "右投右打", defaultPosition = "投手")
            )
        )
        val encoded = "\uFEFF" + BackupCodec.encode(original)
            .replaceFirst("{", "{\"futureUnknownKey\": 123,")
        val decoded = BackupCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(original.teams, decoded?.teams)
        assertEquals(original.players, decoded?.players)
    }

    @Test
    fun backupCodec_roundTripPreservesPracticeToolsAndFormCheckRecords() {
        val sampleRecord = FormCheckRecord(
            id = 9001L,
            playerId = 10L,
            mode = FormCheckMode.PITCHING,
            videoUri = "file:///local/form_check_9001.mp4",
            durationMs = 2500L,
            measuredAt = 1_700_000_000_000L,
            frames = emptyList(),
            diagnosis = FormCheckAnalyzer.analyze(FormCheckMode.PITCHING, emptyList())
        )
        val tools = PracticeToolsData(
            settings = PracticeToolsSettings(speedSoundStopEnabled = true),
            formCheckRecords = listOf(sampleRecord)
        )
        val original = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            teams = listOf(Team(id = 1L, name = "テスト", abbreviation = "テ", isMyTeam = true)),
            practiceToolsData = tools
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(original))
        assertNotNull(decoded)
        assertEquals(1, decoded?.practiceToolsData?.formCheckRecords?.size)
        assertEquals(sampleRecord, decoded?.practiceToolsData?.formCheckRecords?.first())
        assertEquals(true, decoded?.practiceToolsData?.settings?.speedSoundStopEnabled)
    }
}
