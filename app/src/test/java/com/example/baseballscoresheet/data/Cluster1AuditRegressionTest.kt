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
}
