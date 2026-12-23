package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.stats.StatsImageExporter
import com.example.baseballscoresheet.util.SecurityUtils
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.Charset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cluster 1（保存・バックアップ・シーズン・CSV・カスタム指標・設定）監査24件の回帰テスト。
 */
class Cluster1AuditRegressionTest {

    // 1. JsonFileStore: アトミック置換＋破損ファイルの空上書き保護
    @Test
    fun jsonFileStore_writeAtomicallyAndBlocksEmptyOverwriteAfterCorruption() {
        val dir = java.nio.file.Files.createTempDirectory("jfs_test_").toFile()
        try {
            val store = JsonFileStore(dir)
            val target = store.file("items.json")

            assertTrue(store.writeList(target, listOf("a", "b")))
            assertEquals(listOf("a", "b"), store.readList<String>(target))

            // 破損ファイルを作って readList → 空リスト返却＋corruptedFiles登録
            target.writeText("{broken json")
            assertEquals(emptyList<String>(), store.readList<String>(target))

            // 破損直後の空リスト上書きはブロックされる
            assertFalse(store.writeList<String>(target, emptyList()))

            // 非空データの明示保存なら回復可能
            assertTrue(store.writeList(target, listOf("recovered")))
            assertEquals(listOf("recovered"), store.readList<String>(target))
        } finally {
            dir.deleteRecursively()
        }
    }

    // 2. GameDataStore: Game.id と LineupPlan.id が衝突しても deleteLineupPlan で試合オーダーが消えない
    @Test
    fun gameDataStore_deleteLineupPlan_doesNotDeleteCollidingGameLineups() = runBlocking {
        val dir = java.nio.file.Files.createTempDirectory("gds_test_").toFile()
        try {
            val jsonStore = JsonFileStore(dir)
            val gds = GameDataStore(jsonStore, Dispatchers.Unconfined)
            val collidingId = 100L
            val game = Game(id = collidingId, date = "2026-12-23", homeTeamId = 1L, visitorTeamId = 2L, location = "球場", memo = "")
            val plan = LineupPlan(id = collidingId, title = "計画", teamId = 1L, date = "2026-12-23", createdAt = 1L)
            val lineup = GameLineup(gameId = collidingId, playerId = 10L, teamId = 1L, battingOrder = 1, position = "ピッチャー", isStarter = true)

            gds.insertGame(game) { null }
            gds.insertLineupPlan(plan) { null }
            gds.insertLineups(listOf(lineup), { emptyList() }, { emptyList() })

            gds.deleteLineupPlan(collidingId)

            assertTrue(gds.lineupPlans.value.none { it.id == collidingId })
            assertEquals(1, gds.lineups.value.count { it.gameId == collidingId })
        } finally {
            dir.deleteRecursively()
        }
    }

    // 4. SecurityUtils: Shift-JIS (MS932) CSV の自動デコード
    @Test
    fun securityUtils_decodesUtf8AndFallsBackToMs932() {
        val text = "日付,選手名\n2026-04-12,山田 太郎"
        val utf8 = text.toByteArray(Charsets.UTF_8)
        val ms932 = text.toByteArray(Charset.forName("MS932"))

        assertEquals(text, SecurityUtils.readTextAutoCharsetWithLimit(ByteArrayInputStream(utf8), 1024))
        assertEquals(text, SecurityUtils.readTextAutoCharsetWithLimit(ByteArrayInputStream(ms932), 1024))
    }

    // 6. SeasonLogic: 西暦誤認防止と不正日付境界の false 返却
    @Test
    fun seasonLogic_gradeRegexAndDateBounds() {
        assertEquals("2026年卒", SeasonLogic.advanceCoachLabel("2026年卒"))
        assertFalse(SeasonLogic.coachMatchesGrade("2026年卒", "6年"))
        assertFalse(SeasonLogic.coachMatchesGrade("2025年就任", "5年"))
        assertTrue(SeasonLogic.coachMatchesGrade("6年父", "6年"))
        assertEquals("OB", SeasonLogic.advanceCoachLabel("6年父"))
        assertFalse(SeasonLogic.isGraduatingCoachLabel("2026年OB"))
        assertTrue(SeasonLogic.isDateInBounds("2026-05-01", "2026-04-01", "2026-06-30"))
        assertFalse(SeasonLogic.isDateInBounds("2026-05-01", "invalid-date", "2026-06-30"))
        assertFalse(SeasonLogic.isDateInBounds("2026-05-01", "2026-04-01", "2026/99/99"))
    }

    // 7. StatsImageExporter: Bitmap 上限ガードスケール計算
    @Test
    fun statsImageExporter_computeSafeBitmapScaleClampsLargeImages() {
        assertEquals(1f, StatsImageExporter.computeSafeBitmapScale(1080, 1200), 0.001f)
        val largeScale = StatsImageExporter.computeSafeBitmapScale(2000, 16000)
        assertTrue(largeScale < 1f)
        assertTrue((2000 * largeScale) * (16000 * largeScale) <= 8_100_000f)
    }

    // 8. CsvStatsImporter: パーサー不具合7件の検証
    @Test
    fun csvStatsImporter_auditFixes() {
        val players = listOf(
            Player(id = 1L, teamId = 1L, name = "山田 太郎", kana = "", defaultUniformNumber = 10, throwBat = "右投右打")
        )

        // parseInningsToOutsOrNull: 末尾「回」除去、負数・不正小数拒否
        assertEquals(11, CsvStatsImporter.parseInningsToOutsOrNull("3.2回"))
        assertEquals(10, CsvStatsImporter.parseInningsToOutsOrNull("3 1/3"))
        assertNull(CsvStatsImporter.parseInningsToOutsOrNull("-1.0"))
        assertNull(CsvStatsImporter.parseInningsToOutsOrNull("3.5"))

        // 不正日付・氏名不一致・負数・Q付き英字ヘッダー
        val pitchingCsv = """
            日付,背番号,選手名,投球回,失点
            2026/99/99,10,別人 花子,3.5,-2
        """.trimIndent()
        val pitchResult = CsvStatsImporter.parse(pitchingCsv, CsvImportMode.PITCHING, players)
        assertEquals(1, pitchResult.pitcherRows.size)
        assertNull("背番号一致でも氏名不一致なら未紐付けにすべき", pitchResult.pitcherRows[0].matchedPlayer)
        assertNotNull(pitchResult.pitcherRows[0].errorReason)
        assertEquals(0, pitchResult.pitcherRows[0].line.runsAllowed)
        assertTrue(pitchResult.warnings.isNotEmpty())

        // クォート内カンマを含むタブ区切り検出
        val tsv = "\"日付,メモ\"\t対戦相手\t得点\t失点\n\"2026-04-12,練習\"\t東小\t5\t3"
        val tsvResult = CsvStatsImporter.parse(tsv, CsvImportMode.GAME_RESULTS, players)
        assertEquals(1, tsvResult.gameResultRows.size)
    }

    // 9. CustomMetricEvaluator: リテラル / 0 の拒否と単項演算子入れ子ガード
    @Test
    fun customMetricEvaluator_rejectsLiteralZeroDiv() {
        assertNotNull(CustomMetricEvaluator.validate("H / 0", CustomMetricTarget.BATTER))
        assertNotNull(CustomMetricEvaluator.validate("H / 0.0", CustomMetricTarget.BATTER))
        assertNull(CustomMetricEvaluator.validate("H / AB", CustomMetricTarget.BATTER))
        assertNull(CustomMetricEvaluator.validate("-(H + BB) / PA", CustomMetricTarget.BATTER))
    }

    // 10. AppUpdateChecker / StatsExporter / TeamDataStore
    @Test
    fun appUpdateChecker_statsExporter_teamDataStore_fixes() = runBlocking {
        // sanitizeReleaseUrl & preRelease SemVer
        val prefix = "https://github.com/cogito-droidk/baseballmng/releases/"
        val fallback = "https://github.com/cogito-droidk/baseballmng/releases/latest"
        assertEquals(fallback, AppUpdateChecker.sanitizeReleaseUrl("$prefix../evil", prefix, fallback))
        assertEquals(fallback, AppUpdateChecker.sanitizeReleaseUrl("$prefix%2e%2e/evil", prefix, fallback))
        assertEquals(fallback, AppUpdateChecker.sanitizeReleaseUrl("https://evil.example/releases/", prefix, fallback))
        assertTrue(AppUpdateChecker.isNewerVersion("1.2.0-rc1", "1.2.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.2.0", "1.2.0-rc1"))

        // csvEscape: ゼロ幅スペースやBOM後の数式トリガー無害化
        assertTrue(StatsExporter.csvEscape("\u200B=SUM(A1:A2)").startsWith("'"))
        assertTrue(StatsExporter.csvEscape("\uFEFF+1").startsWith("'"))
        assertTrue(StatsExporter.csvEscape(" \t@cmd").startsWith("'"))

        // TeamDataStore.deleteTeam: 自チーム削除時に自チーム不在にならない
        val dir = java.nio.file.Files.createTempDirectory("tds_test_").toFile()
        try {
            val store = JsonFileStore(dir)
            val dispatch = DispatchDataStore(store, Dispatchers.Unconfined)
            val teamStore = TeamDataStore(store, dispatch, Dispatchers.Unconfined)
            teamStore.insertTeam(Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true))
            teamStore.insertTeam(Team(id = 2L, name = "相手", abbreviation = "相", isMyTeam = false))
            teamStore.deleteTeam(1L)
            assertTrue(teamStore.teams.value.any { it.isMyTeam })
        } finally {
            dir.deleteRecursively()
        }
    }

    // --- Round 2 回帰テスト (Cluster 1: #1, #3, #4, #6, #7) ---

    // R2-#1. 試合用 lineup とプラン用 planLineups の保存・バックアップ完全分離（同一ID衝突時）
    @Test
    fun backupCoordinator_separatesGameLineupsAndPlanLineups() = runBlocking {
        val dir = java.nio.file.Files.createTempDirectory("r2_backup_sep_").toFile()
        try {
            val repo = DefaultDataRepository(dir, ioDispatcher = Dispatchers.Unconfined)
            val sharedId = 500L
            val game = Game(id = sharedId, date = "2026-12-23", homeTeamId = 1L, visitorTeamId = 2L, location = "球場", memo = "")
            val plan = LineupPlan(id = sharedId, title = "検討プラン", teamId = 1L, date = "2026-12-23", createdAt = 1L)
            val gameLineup = GameLineup(gameId = sharedId, playerId = 10L, teamId = 1L, battingOrder = 1, position = "ピッチャー", isStarter = true)
            val planLineup = GameLineup(gameId = sharedId, playerId = 20L, teamId = 1L, battingOrder = 1, position = "キャッチャー", isStarter = true)

            repo.insertGame(game)
            repo.insertLineupPlan(plan)
            repo.insertLineups(listOf(gameLineup))
            repo.insertPlanLineups(sharedId, listOf(planLineup))

            val exportedJson = repo.exportAllData()
            val backup = repo.parseBackupData(exportedJson)
            assertNotNull(backup)
            assertEquals(1, backup!!.lineups.size)
            assertEquals(sharedId, backup.lineups[0].gameId)
            assertEquals(10L, backup.lineups[0].playerId)
            assertEquals("ピッチャー", backup.lineups[0].position)
            val backupPlanLineups = backup.planLineups.orEmpty()
            assertEquals(1, backupPlanLineups.size)
            assertEquals(sharedId, backupPlanLineups[0].gameId)
            assertEquals(20L, backupPlanLineups[0].playerId)
            assertEquals("キャッチャー", backupPlanLineups[0].position)

            // プランのみ復元しても試合オーダーが汚染・消失しない
            val dir2 = java.nio.file.Files.createTempDirectory("r2_backup_sep2_").toFile()
            try {
                val repo2 = DefaultDataRepository(dir2, ioDispatcher = Dispatchers.Unconfined)
                repo2.insertGame(game)
                repo2.insertLineups(listOf(gameLineup))

                val planOnlyBackup = backup.copy(
                    includedCategories = listOf(BackupCategory.LINEUP_PLANS.name),
                    games = emptyList(),
                    lineups = emptyList()
                )
                assertTrue(repo2.importAllData(planOnlyBackup))
                val reExported = repo2.parseBackupData(repo2.exportAllData())
                assertNotNull(reExported)
                // lineups.json と plan_lineups.json が相互汚染せず独立保持されていること
                assertEquals(1, reExported!!.lineups.size)
                assertEquals(10L, reExported.lineups[0].playerId)
                assertEquals("ピッチャー", reExported.lineups[0].position)
                val reExportedPlanLineups = reExported.planLineups.orEmpty()
                assertEquals(1, reExportedPlanLineups.size)
                assertEquals(20L, reExportedPlanLineups[0].playerId)
                assertEquals("キャッチャー", reExportedPlanLineups[0].position)
                // 互換ビュー lineups では衝突時に試合側が優先され、プラン行が混入しないこと
                assertTrue(repo2.lineups.value.any { it.playerId == 10L && it.position == "ピッチャー" })
                assertFalse(repo2.lineups.value.any { it.playerId == 20L && it.position == "キャッチャー" })
            } finally {
                dir2.deleteRecursively()
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    // R2-#3. importGameData: ID衝突時に既存チーム/選手/試合を上書きせず新ID採番＋全FK再マップ
    @Test
    fun dataRepository_importGameData_remapsCollidingIdsAndFks() = runBlocking {
        val dir = java.nio.file.Files.createTempDirectory("r2_import_remap_").toFile()
        try {
            val repo = DefaultDataRepository(dir, ioDispatcher = Dispatchers.Unconfined)
            val localMyTeam = Team(id = 1L, name = "ローカル自チーム", abbreviation = "自", isMyTeam = true)
            val localOppTeam = Team(id = 2L, name = "ローカル相手", abbreviation = "相", isMyTeam = false)
            val localPlayer = Player(id = 10L, teamId = 1L, name = "ローカル選手", kana = "", defaultUniformNumber = 1, throwBat = "右投右打")
            val localGame = Game(id = 100L, date = "2026-01-01", homeTeamId = 1L, visitorTeamId = 2L, location = "ローカル球場", memo = "")
            repo.insertTeam(localMyTeam)
            repo.insertTeam(localOppTeam)
            repo.insertPlayer(localPlayer)
            repo.insertGame(localGame)

            // 衝突するIDを持つ外部試合データ
            val incomingHome = Team(id = 1L, name = "外部ホーム", abbreviation = "外H", isMyTeam = true)
            val incomingVisitor = Team(id = 2L, name = "外部ビジター", abbreviation = "外V", isMyTeam = false)
            val incomingBatter = Player(id = 10L, teamId = 1L, name = "外部打者", kana = "", defaultUniformNumber = 5, throwBat = "右投左打")
            val incomingPitcher = Player(id = 11L, teamId = 2L, name = "外部投手", kana = "", defaultUniformNumber = 18, throwBat = "右投右打")
            val incomingGame = Game(id = 100L, date = "2026-12-23", homeTeamId = 1L, visitorTeamId = 2L, location = "外部球場", memo = "")
            val incomingLineup = GameLineup(gameId = 100L, playerId = 10L, teamId = 1L, battingOrder = 1, position = "センター", isStarter = true)
            val incomingPitch = PitchRecord(
                id = 1L,
                gameId = 100L,
                inning = 1,
                isTop = true,
                batterId = 10L,
                pitcherId = 11L,
                pitchNumberInAtBat = 1,
                pitchResult = "ボール",
                runnerStatusBefore = "000",
                runnerStatusAfter = "000",
                runnerMovements = listOf(RunnerMovement(playerId = 10L, fromBase = 0, toBase = 1))
            )
            val incomingSub = GameSubstitution(
                id = 1L,
                gameId = 100L,
                inning = 2,
                isTop = true,
                teamId = 1L,
                battingOrder = 1,
                outPlayerId = 10L,
                inPlayerId = 11L,
                type = "代打"
            )
            val exportData = GameExportData(
                game = incomingGame,
                homeTeam = incomingHome,
                visitorTeam = incomingVisitor,
                homePlayers = listOf(incomingBatter),
                visitorPlayers = listOf(incomingPitcher),
                lineups = listOf(incomingLineup),
                pitchRecords = listOf(incomingPitch),
                substitutions = listOf(incomingSub)
            )
            val json = kotlinx.serialization.json.Json.encodeToString(GameExportData.serializer(), exportData)
            assertTrue(repo.importGameData(json))

            // 既存のローカルデータは上書きされていない
            assertEquals("ローカル自チーム", repo.teams.value.first { it.id == 1L }.name)
            assertTrue(repo.teams.value.first { it.id == 1L }.isMyTeam)
            assertEquals("ローカル選手", repo.players.value.first { it.id == 10L }.name)
            assertEquals("ローカル球場", repo.games.value.first { it.id == 100L }.location)

            // 外部試合は別IDで追加され、全FKが新IDへ再マップされている
            val importedGame = repo.games.value.first { it.location == "外部球場" }
            assertTrue(importedGame.id != 100L)
            assertTrue(importedGame.homeTeamId != 1L)
            assertTrue(importedGame.visitorTeamId != 2L)

            val importedBatter = repo.players.value.first { it.name == "外部打者" }
            val importedPitcher = repo.players.value.first { it.name == "外部投手" }
            assertTrue(importedBatter.id != 10L)
            assertEquals(importedGame.homeTeamId, importedBatter.teamId)
            assertEquals(importedGame.visitorTeamId, importedPitcher.teamId)

            val importedLineup = repo.lineups.value.first { it.gameId == importedGame.id }
            assertEquals(importedBatter.id, importedLineup.playerId)
            assertEquals(importedGame.homeTeamId, importedLineup.teamId)

            val importedPitch = repo.pitchRecords.value.first { it.gameId == importedGame.id }
            assertEquals(importedBatter.id, importedPitch.batterId)
            assertEquals(importedPitcher.id, importedPitch.pitcherId)
            assertEquals(importedBatter.id, importedPitch.runnerMovements.first().playerId)

            val importedSub = repo.substitutions.value.first { it.gameId == importedGame.id }
            assertEquals(importedGame.homeTeamId, importedSub.teamId)
            assertEquals(importedBatter.id, importedSub.outPlayerId)
            assertEquals(importedPitcher.id, importedSub.inPlayerId)
        } finally {
            dir.deleteRecursively()
        }
    }

    // R2-#4. StatsImageExporter: 極端に縦長でも MAX_BITMAP_DIM (8192) と MAX_BITMAP_PIXELS を厳守
    @Test
    fun statsImageExporter_computeSafeBitmapScale_respectsMaxDimWithoutFloor() {
        val rawW = 1080
        val rawH = 100_000
        val scale = StatsImageExporter.computeSafeBitmapScale(rawW, rawH)
        assertTrue(scale < 0.2f)
        assertTrue((rawH * scale) <= 8192f + 1f)
        assertTrue((rawW * scale) * (rawH * scale) <= 8_000_000f + 1000f)
    }

    // R2-#6. StatsExporter: NBSP (\u00A0) 等の Unicode 空白文字先頭の数式セルも無害化
    @Test
    fun statsExporter_csvEscape_neutralizesUnicodeSpaceFormulas() {
        assertTrue(StatsExporter.csvEscape("\u00A0=CMD()").startsWith("'"))
        assertTrue(StatsExporter.csvEscape("\u2007+1+1").startsWith("'"))
        assertTrue(StatsExporter.csvEscape("\u202F-2").startsWith("'"))
    }

    // R2-#7. AppUpdateChecker: SemVer 2.0.0 §11.4 プレリリース比較
    @Test
    fun appUpdateChecker_semVerPreReleaseComparison() {
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.0-alpha.2", "1.0.0-alpha.10"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.0-alpha.10", "1.0.0-alpha.2"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.0-alpha.1", "1.0.0-alpha.beta"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.0-alpha.beta", "1.0.0-alpha.1"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.0-alpha", "1.0.0-alpha.1"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.0-alpha.1", "1.0.0-alpha.1"))
    }
}
