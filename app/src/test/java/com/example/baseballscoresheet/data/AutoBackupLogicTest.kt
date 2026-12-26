package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupLogicTest {

    @Test
    fun shouldRunAutoBackup_requiresEnabledAndNonBlankUri() {
        assertFalse(AutoBackupLogic.shouldRunAutoBackup(AppSettings()))
        assertFalse(
            AutoBackupLogic.shouldRunAutoBackup(
                AppSettings(autoBackupEnabled = true, autoBackupTreeUri = "  ")
            )
        )
        assertFalse(
            AutoBackupLogic.shouldRunAutoBackup(
                AppSettings(autoBackupEnabled = false, autoBackupTreeUri = "content://tree/123")
            )
        )
        assertTrue(
            AutoBackupLogic.shouldRunAutoBackup(
                AppSettings(autoBackupEnabled = true, autoBackupTreeUri = "content://tree/123")
            )
        )
    }

    @Test
    fun formatLastSyncedLabel_handlesZeroAndPositiveTimestamp() {
        assertEquals("未実行", AutoBackupLogic.formatLastSyncedLabel(0L))
        assertEquals("未実行", AutoBackupLogic.formatLastSyncedLabel(-1L))
        val formatted = AutoBackupLogic.formatLastSyncedLabel(1700000000000L)
        assertTrue(formatted.matches(Regex("""^\d{4}/\d{2}/\d{2} \d{2}:\d{2}$""")))
    }

    @Test
    fun extractFolderDisplayName_parsesEncodedSafTreeUri() {
        assertEquals("未設定", AutoBackupLogic.extractFolderDisplayName(""))
        assertEquals(
            "Backups",
            AutoBackupLogic.extractFolderDisplayName(
                "content://com.android.externalstorage.documents/tree/primary%3ABaseball%2FBackups"
            )
        )
        assertEquals(
            "SDCardBackup",
            AutoBackupLogic.extractFolderDisplayName(
                "content://com.android.externalstorage.documents/tree/1234-5678%3ASDCardBackup"
            )
        )
    }

    @Test
    fun isValidBackupPayload_validatesJsonStructureAndFormatVersion() {
        assertTrue(
            AutoBackupLogic.isValidBackupPayload(
                """{"formatVersion": 3, "teams": []}"""
            )
        )
        assertTrue(
            AutoBackupLogic.isValidBackupPayload(
                "\uFEFF  {\"formatVersion\": 2}  "
            )
        )
        assertFalse(AutoBackupLogic.isValidBackupPayload(""))
        assertFalse(AutoBackupLogic.isValidBackupPayload("not json"))
        assertFalse(AutoBackupLogic.isValidBackupPayload("""{"teams": []}"""))
    }

    @Test
    fun shouldShowSetupPrompt_onlyWhenUnconfiguredAndNotDismissed() {
        assertTrue(AutoBackupLogic.shouldShowSetupPrompt(AppSettings()))
        assertFalse(AutoBackupLogic.shouldShowSetupPrompt(AppSettings(autoBackupPromptDismissed = true)))
        assertFalse(AutoBackupLogic.shouldShowSetupPrompt(AppSettings(autoBackupEnabled = true, autoBackupTreeUri = "content://x")))
        assertFalse(AutoBackupLogic.shouldShowSetupPrompt(AppSettings(autoBackupTreeUri = "content://x")))
    }
}
