package com.example.baseballscoresheet.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.ByteArrayOutputStream
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * SAF（Storage Access Framework）による片方向オートバックアップの純粋ロジック群。
 * JVM 単体テスト可能に分離し、minSdk 24 互換・Locale.US 明示・非 null 強制不使用を遵守する。
 */
object AutoBackupLogic {
    const val AUTO_BACKUP_FILENAME = "baseballscore_auto_backup.json"
    const val AUTO_BACKUP_BAK_FILENAME = "baseballscore_auto_backup.bak.json"
    const val MIME_JSON = "application/json"
    const val DEBOUNCE_MILLIS = 5_000L
    private const val MAX_BAK_READ_BYTES = 20L * 1024L * 1024L

    fun shouldRunAutoBackup(settings: AppSettings): Boolean =
        settings.autoBackupEnabled && settings.autoBackupTreeUri.isNotBlank()

    /** ホーム画面の初回案内を出すか（未設定かつ未非表示のとき）。 */
    fun shouldShowSetupPrompt(settings: AppSettings): Boolean =
        !settings.autoBackupPromptDismissed &&
            !settings.autoBackupEnabled &&
            settings.autoBackupTreeUri.isBlank()

    fun formatLastSyncedLabel(lastSyncedAt: Long): String {
        if (lastSyncedAt <= 0L) return "未実行"
        val formatter = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
        return formatter.format(Date(lastSyncedAt))
    }

    /**
     * SAF Tree URI 文字列から表示用のフォルダ名を抽出する。
     */
    fun extractFolderDisplayName(rawUriString: String): String {
        val trimmed = rawUriString.trim()
        if (trimmed.isEmpty()) return "未設定"
        val decoded = try {
            URLDecoder.decode(trimmed, "UTF-8")
        } catch (_: Exception) {
            trimmed
        }
        val treePart = decoded.substringAfter("/tree/", decoded)
            .substringAfterLast(':', decoded.substringAfter("/tree/", decoded))
            .trimEnd('/')
        val folderName = treePart.substringAfterLast('/').trim()
        return folderName.ifEmpty { "選択済みフォルダ" }
    }

    fun isValidBackupPayload(json: String): Boolean {
        val trimmed = json.removePrefix("\uFEFF").trim()
        return trimmed.startsWith("{") && trimmed.endsWith("}") && trimmed.contains("\"formatVersion\"")
    }

    internal fun maxBakReadBytes(): Long = MAX_BAK_READ_BYTES
}

sealed interface AutoBackupSyncResult {
    data class Success(val syncedAt: Long) : AutoBackupSyncResult
    data class Skipped(val reason: String) : AutoBackupSyncResult
    data class Failure(val message: String) : AutoBackupSyncResult
}

/**
 * SAF の指定フォルダへ最新バックアップ JSON を安全に自動書き出し（片方向オート同期）するマネージャ。
 * - 特殊な全ファイルアクセス権限は使用せず、ACTION_OPEN_DOCUMENT_TREE の永続 URI 権限のみを利用する。
 * - 書き込み前に既存の最新ファイルを `.bak.json` へ退避し、途中クラッシュ時の全損を防ぐ。
 * - 権限失効や書き込み失敗時はアプリ動作を止めず、`AppSettings.autoBackupLastError` へ記録する。
 */
class AutoBackupManager internal constructor(
    private val settingsStore: SettingsDataStore,
    private val exportBackupJson: suspend () -> String,
    private val ioDispatcher: CoroutineDispatcher
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val syncMutex = Mutex()
    private var debouncedJob: Job? = null

    fun scheduleDebouncedSync(context: Context) {
        val settings = settingsStore.appSettings.value
        if (!AutoBackupLogic.shouldRunAutoBackup(settings)) return
        val appContext = context.applicationContext
        debouncedJob?.cancel()
        debouncedJob = scope.launch {
            delay(AutoBackupLogic.DEBOUNCE_MILLIS)
            syncNow(appContext)
        }
    }

    fun triggerOnBackgroundIfEnabled(context: Context) {
        val settings = settingsStore.appSettings.value
        if (!AutoBackupLogic.shouldRunAutoBackup(settings)) return
        val appContext = context.applicationContext
        debouncedJob?.cancel()
        scope.launch {
            syncNow(appContext)
        }
    }

    suspend fun syncNow(context: Context): AutoBackupSyncResult = withContext(ioDispatcher) {
        syncMutex.withLock {
            val settings = settingsStore.appSettings.value
            if (!settings.autoBackupEnabled) {
                return@withLock AutoBackupSyncResult.Skipped("自動バックアップ同期はオフです")
            }
            if (settings.autoBackupTreeUri.isBlank()) {
                val msg = "保存先フォルダが未設定です"
                settingsStore.recordAutoBackupResult(lastError = msg)
                return@withLock AutoBackupSyncResult.Failure(msg)
            }

            val resolver = context.applicationContext.contentResolver
            val treeUri = try {
                Uri.parse(settings.autoBackupTreeUri)
            } catch (_: Exception) {
                val msg = "保存先フォルダの指定が不正です。再選択してください"
                settingsStore.recordAutoBackupResult(lastError = msg)
                return@withLock AutoBackupSyncResult.Failure(msg)
            }

            if (!hasPersistedWritePermission(resolver, treeUri)) {
                val msg = "保存先フォルダへのアクセス権限が失効しています。保存先を再選択してください"
                settingsStore.recordAutoBackupResult(lastError = msg)
                return@withLock AutoBackupSyncResult.Failure(msg)
            }

            try {
                val payload = exportBackupJson()
                if (!AutoBackupLogic.isValidBackupPayload(payload)) {
                    val msg = "バックアップデータの生成に失敗しました"
                    settingsStore.recordAutoBackupResult(lastError = msg)
                    return@withLock AutoBackupSyncResult.Failure(msg)
                }

                val treeDocumentId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentDocumentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocumentId)

                // 1) 既存の最新バックアップがある場合は .bak.json へ安全に退避
                val existingUri = findChildDocumentUri(
                    resolver = resolver,
                    treeUri = treeUri,
                    parentDocumentId = treeDocumentId,
                    targetDisplayName = AutoBackupLogic.AUTO_BACKUP_FILENAME
                )
                if (existingUri != null && isReadableValidBackupStream(resolver, existingUri)) {
                    val bakUri = findChildDocumentUri(
                        resolver = resolver,
                        treeUri = treeUri,
                        parentDocumentId = treeDocumentId,
                        targetDisplayName = AutoBackupLogic.AUTO_BACKUP_BAK_FILENAME
                    ) ?: DocumentsContract.createDocument(
                        resolver,
                        parentDocumentUri,
                        AutoBackupLogic.MIME_JSON,
                        AutoBackupLogic.AUTO_BACKUP_BAK_FILENAME
                    )
                    if (bakUri == null) {
                        error("直前バックアップ(.bak.json)を作成できないため上書きを中止しました")
                    }
                    val bakOk = copyStreamSafely(resolver, existingUri, bakUri)
                    if (!bakOk) {
                        error("直前バックアップ(.bak.json)の退避に失敗したため上書きを中止しました")
                    }
                }

                // 2) 最新バックアップ JSON を書き出し
                val targetUri = existingUri ?: DocumentsContract.createDocument(
                    resolver,
                    parentDocumentUri,
                    AutoBackupLogic.MIME_JSON,
                    AutoBackupLogic.AUTO_BACKUP_FILENAME
                ) ?: error("バックアップファイルを作成できませんでした")

                writeUtf8(resolver, targetUri, payload)

                val now = System.currentTimeMillis()
                settingsStore.recordAutoBackupResult(lastSyncedAt = now, lastError = "")
                AutoBackupSyncResult.Success(now)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message?.takeIf { it.isNotBlank() }
                    ?: "保存先フォルダへの書き出しに失敗しました"
                settingsStore.recordAutoBackupResult(lastError = msg)
                AutoBackupSyncResult.Failure(msg)
            }
        }
    }

    private fun hasPersistedWritePermission(resolver: ContentResolver, treeUri: Uri): Boolean {
        return resolver.persistedUriPermissions.any { permission ->
            permission.uri == treeUri && permission.isWritePermission
        }
    }

    private fun findChildDocumentUri(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocumentId: String,
        targetDisplayName: String
    ): Uri? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        return try {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                if (idIdx < 0 || nameIdx < 0) return@use null
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIdx) == targetDisplayName) {
                        val docId = cursor.getString(idIdx)
                        return@use DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    }
                }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun isReadableValidBackupStream(resolver: ContentResolver, uri: Uri): Boolean {
        return try {
            resolver.openInputStream(uri)?.use { stream ->
                val raw = com.example.baseballscoresheet.util.SecurityUtils
                    .readTextWithLimit(stream, AutoBackupLogic.maxBakReadBytes())
                    .removePrefix("\uFEFF")
                    .trim()
                if (raw.isEmpty() || !raw.startsWith("{") || !raw.endsWith("}")) return@use false
                BackupCodec.decode(raw) != null
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun copyStreamSafely(resolver: ContentResolver, sourceUri: Uri, targetUri: Uri): Boolean {
        return try {
            val input = resolver.openInputStream(sourceUri) ?: return false
            val firstChunk = ByteArray(8192)
            val firstRead = try {
                input.read(firstChunk)
            } catch (_: Exception) {
                input.close()
                return false
            }
            if (firstRead <= 0) {
                input.close()
                return false
            }
            val output = resolver.openOutputStream(targetUri, "wt") ?: run {
                input.close()
                return false
            }
            input.use { inStream ->
                output.use { outStream ->
                    outStream.write(firstChunk, 0, firstRead)
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = inStream.read(buffer)
                        if (read == -1) break
                        if (read > 0) outStream.write(buffer, 0, read)
                    }
                    outStream.flush()
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun writeUtf8(resolver: ContentResolver, uri: Uri, content: String) {
        val out = resolver.openOutputStream(uri, "wt")
            ?: error("バックアップファイルを開けませんでした")
        out.use { stream ->
            stream.write(content.toByteArray(Charsets.UTF_8))
            stream.flush()
        }
    }
}
