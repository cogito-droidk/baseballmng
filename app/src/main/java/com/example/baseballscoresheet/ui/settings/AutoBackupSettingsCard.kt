package com.example.baseballscoresheet.ui.settings

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.AutoBackupLogic
import com.example.baseballscoresheet.data.AutoBackupSyncResult
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.DefaultDataRepository
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.icons.outlined.CloudUpload
import com.example.baseballscoresheet.ui.icons.outlined.Save
import kotlinx.coroutines.launch

/**
 * SAF（Storage Access Framework）によるローカルフォルダ自動書き出し（片方向オート同期）設定カード。
 * Issue #49 対応。特殊な全ファイルアクセス権限を使用せず、永続 URI 権限のみを利用する。
 */
@Composable
internal fun AutoBackupSettingsCard(
    repository: DataRepository,
    appSettings: AppSettings,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSyncing by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val defaultRepo = repository as? DefaultDataRepository

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
            Toast.makeText(context, "保存先フォルダへの書き込み権限を取得できませんでした", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }

        val folderLabel = AutoBackupLogic.extractFolderDisplayName(uri.toString())
        scope.launch {
            repository.updateAutoBackupSettings(
                enabled = true,
                treeUri = uri.toString(),
                folderLabel = folderLabel
            )
            if (defaultRepo != null) {
                isSyncing = true
                try {
                    when (val result = defaultRepo.autoBackupManager.syncNow(context)) {
                        is AutoBackupSyncResult.Success -> {
                            Toast.makeText(context, "自動バックアップ先を設定し、初回書き出しを完了しました", Toast.LENGTH_SHORT).show()
                        }
                        is AutoBackupSyncResult.Failure -> {
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        }
                        is AutoBackupSyncResult.Skipped -> Unit
                    }
                } finally {
                    isSyncing = false
                }
            } else {
                Toast.makeText(context, "自動バックアップ先を設定しました", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val hasFolder = appSettings.autoBackupTreeUri.isNotBlank()
    val folderDisplay = appSettings.autoBackupFolderLabel.ifBlank {
        AutoBackupLogic.extractFolderDisplayName(appSettings.autoBackupTreeUri)
    }
    val lastSyncedLabel = AutoBackupLogic.formatLastSyncedLabel(appSettings.autoBackupLastSyncedAt)

    FlatSectionCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Outlined.CloudUpload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "自動バックアップ同期（SAF）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = appSettings.autoBackupEnabled && hasFolder,
                    onCheckedChange = { checked ->
                        if (checked && !hasFolder) {
                            folderPickerLauncher.launch(null)
                        } else {
                            scope.launch {
                                repository.updateAutoBackupSettings(
                                    enabled = checked,
                                    treeUri = appSettings.autoBackupTreeUri,
                                    folderLabel = appSettings.autoBackupFolderLabel
                                )
                            }
                        }
                    }
                )
            }

            Text(
                text = "指定した端末内フォルダへ最新JSONを片方向で自動書き出しします（直前世代を .bak.json として保護）。SDカードや外部同期アプリ用フォルダを指定できます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        text = "保存先フォルダ: $folderDisplay",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "最終書き出し: $lastSyncedLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (appSettings.autoBackupLastError.isNotBlank()) {
                        Text(
                            text = "エラー: ${appSettings.autoBackupLastError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (isSyncing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Button(
                onClick = { folderPickerLauncher.launch(null) },
                enabled = !isSyncing,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (hasFolder) "保存先フォルダを変更" else "保存先フォルダを選択")
            }

            if (hasFolder) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (defaultRepo == null || isSyncing) return@OutlinedButton
                            scope.launch {
                                isSyncing = true
                                try {
                                    when (val result = defaultRepo.autoBackupManager.syncNow(context)) {
                                        is AutoBackupSyncResult.Success -> {
                                            Toast.makeText(context, "自動バックアップを書き出しました", Toast.LENGTH_SHORT).show()
                                        }
                                        is AutoBackupSyncResult.Failure -> {
                                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                                        }
                                        is AutoBackupSyncResult.Skipped -> {
                                            Toast.makeText(context, result.reason, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                } finally {
                                    isSyncing = false
                                }
                            }
                        },
                        enabled = !isSyncing && appSettings.autoBackupEnabled,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Outlined.Save,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text("今すぐ書き出し")
                    }
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        enabled = !isSyncing,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("解除")
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("自動バックアップ同期を解除") },
            text = { Text("保存先フォルダとの連携を解除します。フォルダ内のバックアップファイル自体は削除されません。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        scope.launch {
                            repository.updateAutoBackupSettings(
                                enabled = false,
                                treeUri = "",
                                folderLabel = ""
                            )
                            Toast.makeText(context, "自動バックアップ設定を解除しました", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("解除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("キャンセル")
                }
            }
        )
    }
}
