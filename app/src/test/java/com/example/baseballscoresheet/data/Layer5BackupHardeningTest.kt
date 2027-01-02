package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.share.ShareFileHelper
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Layer5BackupHardeningTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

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
            teams = listOf(Team(id = 1L, name = "テストチーム", shortName = "テスト", isMyTeam = true)),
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
    fun jsonFileStore_readObject_blankFileReturnsNullWithoutQuarantine() {
        val store = JsonFileStore()
        val file = tempFolder.newFile("blank_settings.json").apply { writeText("   \n\t  ") }
        val result: AppSettings? = store.readObject(file)
        assertNull(result)
        assertTrue(file.exists())
        assertTrue(tempFolder.root.listFiles()?.none { it.name.contains(".corrupted.") } == true)
    }

    @Test
    fun shareFileHelper_cleanupOldFilesInDir_preservesFreshEmptySubdir() {
        val root = tempFolder.newFolder("shared_cleanup")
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
