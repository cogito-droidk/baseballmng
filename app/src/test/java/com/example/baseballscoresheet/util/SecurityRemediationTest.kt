package com.example.baseballscoresheet.util

import com.example.baseballscoresheet.data.CustomMetricEvaluator
import com.example.baseballscoresheet.data.CustomMetricTarget
import com.example.baseballscoresheet.data.StatsExporter
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File

class SecurityRemediationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // --- 1. URL スキーム検証 ---

    @Test
    fun isAllowedExternalUrl_acceptsHttpAndHttps() {
        assertTrue(SecurityUtils.isAllowedExternalUrl("https://www.youtube.com/watch?v=abc123"))
        assertTrue(SecurityUtils.isAllowedExternalUrl("http://example.com/drill"))
        assertTrue(SecurityUtils.isAllowedExternalUrl("  HTTPS://EXAMPLE.COM/video  "))
    }

    @Test
    fun isAllowedExternalUrl_rejectsDangerousOrInvalidSchemes() {
        assertFalse(SecurityUtils.isAllowedExternalUrl(""))
        assertFalse(SecurityUtils.isAllowedExternalUrl("   "))
        assertFalse(SecurityUtils.isAllowedExternalUrl("javascript:alert(1)"))
        assertFalse(SecurityUtils.isAllowedExternalUrl("file:///etc/passwd"))
        assertFalse(SecurityUtils.isAllowedExternalUrl("content://com.example.provider/secret"))
        assertFalse(SecurityUtils.isAllowedExternalUrl("intent://scan/#Intent;end"))
        assertFalse(SecurityUtils.isAllowedExternalUrl("tel:09012345678"))
        assertFalse(SecurityUtils.isAllowedExternalUrl("https://"))
        assertFalse(SecurityUtils.isAllowedExternalUrl("www.youtube.com"))
    }

    // --- 2. CSV Formula Injection 対策 ---

    @Test
    fun csvEscape_neutralizesFormulaPrefixes() {
        assertEquals("'=SUM(A1:A10)", StatsExporter.csvEscape("=SUM(A1:A10)"))
        assertEquals("'+1+2", StatsExporter.csvEscape("+1+2"))
        assertEquals("'-cmd|' /C calc'!A0", StatsExporter.csvEscape("-cmd|' /C calc'!A0"))
        assertEquals("'@SUM(1+1)", StatsExporter.csvEscape("@SUM(1+1)"))
        assertEquals("'\t123", StatsExporter.csvEscape("\t123"))
        assertEquals("\"'\r123\"", StatsExporter.csvEscape("\r123"))
    }

    @Test
    fun csvEscape_quotesCommaQuoteNewlineAndCarriageReturn() {
        assertEquals("\"山田,太郎\"", StatsExporter.csvEscape("山田,太郎"))
        assertEquals("\"山田\"\"太郎\"\"\"", StatsExporter.csvEscape("山田\"太郎\""))
        assertEquals("\"1行目\n2行目\"", StatsExporter.csvEscape("1行目\n2行目"))
        assertEquals("\"1行目\r\n2行目\"", StatsExporter.csvEscape("1行目\r\n2行目"))
        assertEquals("\"'=A1,B1\"", StatsExporter.csvEscape("=A1,B1"))
        assertEquals("山田太郎", StatsExporter.csvEscape("山田太郎"))
    }

    // --- 3. ファイル名サニタイズ＆境界検証・古い共有ファイル削除 ---

    @Test
    fun createSharedFileInBaseDir_sanitizesTraversalAndEnforcesBoundary() {
        val cacheDir = tempFolder.newFolder("cache")
        val file = ShareFileHelper.createSharedFileInBaseDir(
            baseCacheDir = cacheDir,
            subDir = "../../evil_sub",
            rawFileName = "../../etc/passwd",
            extension = "pdf"
        )
        val sharedRoot = File(cacheDir, "shared")
        assertTrue(SecurityUtils.isWithinDirectory(sharedRoot, file))
        assertTrue(SecurityUtils.isDirectChildOf(file.parentFile!!, file))
        assertTrue(file.name.endsWith(".pdf"))
        assertFalse(file.name.contains(".."))
        assertFalse(file.name.contains("/"))
        assertFalse(file.name.contains("\\"))
    }

    @Test
    fun isWithinDirectory_blocksParentTraversal() {
        val baseDir = tempFolder.newFolder("files")
        val inside = File(baseDir, "drills/img.png")
        val outside = File(baseDir, "../secret.json")

        assertTrue(SecurityUtils.isWithinDirectory(baseDir, inside))
        assertFalse(SecurityUtils.isWithinDirectory(baseDir, outside))
    }

    @Test
    fun cleanupOldFilesInDir_deletesOnlyExpiredFilesAndEmptySubDirs() {
        val sharedRoot = tempFolder.newFolder("shared")
        val subDir = File(sharedRoot, "pdf").apply { mkdirs() }
        val oldDir = File(sharedRoot, "old_only").apply { mkdirs() }
        val now = 1_700_000_000_000L
        val maxAge = 24L * 60L * 60L * 1000L

        val recentFile = File(subDir, "recent.pdf").apply {
            writeText("ok")
            setLastModified(now - 1_000L)
        }
        val oldFile = File(subDir, "old.pdf").apply {
            writeText("old")
            setLastModified(now - maxAge - 1_000L)
        }
        val oldOnlyFile = File(oldDir, "expired.png").apply {
            writeText("old")
            setLastModified(now - maxAge - 5_000L)
        }

        ShareFileHelper.cleanupOldFilesInDir(sharedRoot, nowMs = now, maxAgeMs = maxAge)

        assertTrue(recentFile.exists())
        assertFalse(oldFile.exists())
        assertFalse(oldOnlyFile.exists())
        assertFalse(oldDir.exists())
        assertTrue(sharedRoot.exists())
    }

    // --- 4. ストリーム読み込みバイト数上限 ---

    @Test
    fun readTextWithLimit_readsWithinLimit() {
        val text = "hello,baseball"
        val result = SecurityUtils.readTextWithLimit(
            ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)),
            maxBytes = 1024L
        )
        assertEquals(text, result)
    }

    @Test(expected = InputSizeLimitExceededException::class)
    fun readTextWithLimit_throwsWhenExceedingLimit() {
        val payload = ByteArray(100) { 'a'.code.toByte() }
        SecurityUtils.readTextWithLimit(
            ByteArrayInputStream(payload),
            maxBytes = 50L
        )
    }

    @Test(expected = InputSizeLimitExceededException::class)
    fun readBytesWithLimit_throwsWhenExceedingLimit() {
        val payload = ByteArray(100) { 0x41 }
        SecurityUtils.readBytesWithLimit(
            ByteArrayInputStream(payload),
            maxBytes = 50L
        )
    }

    @Test
    fun readBytesWithLimit_readsExactBytesWithinLimit() {
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        val result = SecurityUtils.readBytesWithLimit(
            ByteArrayInputStream(payload),
            maxBytes = 5L
        )
        assertEquals(payload.toList(), result.toList())
    }

    // --- 5. CustomMetricEvaluator の式長・再帰深度制限 ---

    @Test
    fun customMetricEvaluator_rejectsFormulaExceedingMaxLength() {
        val tooLong = "H+" .repeat(CustomMetricEvaluator.MAX_FORMULA_LENGTH) + "H"
        val error = CustomMetricEvaluator.validate(tooLong, CustomMetricTarget.BATTER)
        assertNotNull(error)
        assertNull(CustomMetricEvaluator.evaluate(tooLong, mapOf("H" to 10.0)))
    }

    @Test
    fun customMetricEvaluator_rejectsExcessiveParenthesisDepthWithoutStackOverflow() {
        val depth = CustomMetricEvaluator.MAX_PARSE_DEPTH + 5
        val nested = "(".repeat(depth) + "H" + ")".repeat(depth)
        val error = CustomMetricEvaluator.validate(nested, CustomMetricTarget.BATTER)
        assertNotNull(error)
        assertNull(CustomMetricEvaluator.evaluate(nested, mapOf("H" to 5.0)))
    }

    @Test
    fun customMetricEvaluator_rejectsExcessiveUnaryDepthWithoutStackOverflow() {
        val depth = CustomMetricEvaluator.MAX_PARSE_DEPTH + 5
        val unary = "-".repeat(depth) + "1"
        val error = CustomMetricEvaluator.validate(unary, CustomMetricTarget.BATTER)
        assertNotNull(error)
        assertNull(CustomMetricEvaluator.evaluate(unary, emptyMap()))
    }

    @Test
    fun customMetricEvaluator_allowsNormalNestedFormula() {
        val formula = "((H + BB) / PA) * 100"
        assertNull(CustomMetricEvaluator.validate(formula, CustomMetricTarget.BATTER))
        val result = CustomMetricEvaluator.evaluate(formula, mapOf("H" to 3.0, "BB" to 2.0, "PA" to 10.0))
        assertEquals(50.0, requireNotNull(result), 0.0001)
    }

    // --- 6. SecurityUtils 追加境界・文字コード自動判定・パス検証 ---

    @Test
    fun readTextAutoCharsetWithLimit_decodesUtf8AndMs932Fallback() {
        val sample = "選手名,背番号\n山田太郎,10"
        val utf8 = SecurityUtils.readTextAutoCharsetWithLimit(
            ByteArrayInputStream(sample.toByteArray(Charsets.UTF_8)),
            maxBytes = 1024L
        )
        assertEquals(sample, utf8)

        val ms932Bytes = sample.toByteArray(java.nio.charset.Charset.forName("MS932"))
        val ms932 = SecurityUtils.readTextAutoCharsetWithLimit(
            ByteArrayInputStream(ms932Bytes),
            maxBytes = 1024L
        )
        assertEquals(sample, ms932)
    }

    @Test(expected = InputSizeLimitExceededException::class)
    fun readTextAutoCharsetWithLimit_throwsWhenExceedingLimit() {
        val bytes = "あいうえお".toByteArray(Charsets.UTF_8)
        SecurityUtils.readTextAutoCharsetWithLimit(ByteArrayInputStream(bytes), maxBytes = 4L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun readBytesWithLimit_rejectsNonPositiveLimit() {
        SecurityUtils.readBytesWithLimit(ByteArrayInputStream(byteArrayOf(1)), maxBytes = 0L)
    }

    @Test
    fun pathBoundaryChecks_handleDirectChildAndSiblingPrefixCollision() {
        val root = tempFolder.newFolder("root")
        val baseDir = File(root, "files").apply { mkdirs() }
        val siblingPrefixDir = File(root, "files_evil").apply { mkdirs() }
        val directChild = File(baseDir, "a.json")
        val grandChild = File(baseDir, "sub/b.json")
        val siblingFile = File(siblingPrefixDir, "c.json")

        assertTrue(SecurityUtils.isDirectChildOf(baseDir, directChild))
        assertFalse(SecurityUtils.isDirectChildOf(baseDir, grandChild))
        assertFalse(SecurityUtils.isDirectChildOf(baseDir, baseDir))
        assertFalse(SecurityUtils.isDirectChildOf(baseDir, siblingFile))

        assertTrue(SecurityUtils.isWithinDirectory(baseDir, baseDir))
        assertTrue(SecurityUtils.isWithinDirectory(baseDir, grandChild))
        // プレフィックスが一致するだけの兄弟ディレクトリは境界外として拒否
        assertFalse(SecurityUtils.isWithinDirectory(baseDir, siblingFile))
    }

    @Test
    fun deleteDrillNote_doesNotDeleteTraversalPathOutsideDrillImagesDir() = kotlinx.coroutines.runBlocking {
        val filesDir = tempFolder.newFolder("app_files")
        val drillImagesDir = File(filesDir, "drill_images").apply { mkdirs() }
        val insideImage = File(drillImagesDir, "sample.jpg").apply { writeText("img") }
        val protectedFile = File(filesDir, "games.json").apply { writeText("[]") }
        val traversalPath = File(drillImagesDir, "../games.json").path

        val store = com.example.baseballscoresheet.data.JsonFileStore(filesDir)
        val migrationStore = object : com.example.baseballscoresheet.data.PracticeMigrationStore {
            override fun getVersion(): Int = 1
            override fun setVersion(version: Int) {}
        }
        val practiceStore = com.example.baseballscoresheet.data.PracticeDataStore(
            store = store,
            migrationStore = migrationStore,
            ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        )
        val note = com.example.baseballscoresheet.data.DrillNote(
            id = 1L,
            title = "テストドリル",
            category = "打撃",
            description = "",
            imageUris = listOf(insideImage.path, traversalPath)
        )
        practiceStore.insertDrillNote(note)
        practiceStore.deleteDrillNote(1L)

        assertFalse(insideImage.exists())
        assertTrue(protectedFile.exists())
    }

    @Test
    fun cleanupOldFilesInDir_preservesFreshEmptySubdir() {
        val root = tempFolder.newFolder("shared_cleanup_fresh")
        val now = 1_000_000_000L
        val maxAge = 86_400_000L

        val freshDir = File(root, "fresh_ocr").apply {
            mkdirs()
            setLastModified(now - 1_000L)
        }
        val staleDir = File(root, "stale_dir").apply {
            mkdirs()
            setLastModified(now - maxAge - 10_000L)
        }
        val staleFile = File(staleDir, "old.png").apply {
            writeText("old")
            setLastModified(now - maxAge - 10_000L)
        }
        val freshFile = File(root, "recent.png").apply {
            writeText("recent")
            setLastModified(now - 1_000L)
        }

        ShareFileHelper.cleanupOldFilesInDir(root, nowMs = now, maxAgeMs = maxAge)

        assertTrue(freshDir.exists())
        assertTrue(freshFile.exists())
        assertFalse(staleFile.exists())
        assertFalse(staleDir.exists())
    }
}
