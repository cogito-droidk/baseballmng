package com.example.baseballscoresheet.ui.practicetools

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.baseballscoresheet.data.FormCheckRecord
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * フォームチェック保存時に動画をアプリ内ストレージへコピーし、
 * 履歴押し出し・削除後に孤立した動画ファイルを自動削除するヘルパー。
 */
object FormCheckVideoStorage {
    private const val DIR_NAME = "form_check_videos"
    private const val MAX_COPY_SIZE_BYTES = 50L * 1024L * 1024L // 50MB
    private const val COPY_BUFFER_BYTES = 64 * 1024

    private fun storageDir(context: Context): File = File(context.filesDir, DIR_NAME)

    /**
     * 動画を `filesDir/form_check_videos/form_${recordId}.mp4` へコピーして `file://` URI 文字列を返す。
     * - すでに `form_check_videos` 配下の `file://` URI であれば再コピーせずそのまま返す。
     * - 50MB を超える場合やコピー失敗時は `null` を返す（呼び出し元で元 URI へフォールバック）。
     */
    suspend fun copyVideoToAppStorage(
        context: Context,
        sourceUri: Uri,
        recordId: Long
    ): String? = withContext(Dispatchers.IO) {
        val dir = storageDir(context)
        if (isAlreadyInAppStorage(sourceUri, dir)) {
            return@withContext sourceUri.toString()
        }
        val sizeBytes = queryFileSize(context, sourceUri)
        if (sizeBytes != null && sizeBytes > MAX_COPY_SIZE_BYTES) {
            return@withContext null
        }

        val destFile = File(dir, "form_${recordId}.mp4")
        runCatching {
            if (!dir.exists() && !dir.mkdirs()) {
                return@runCatching null
            }
            val input = context.contentResolver.openInputStream(sourceUri) ?: return@runCatching null
            var totalBytes = 0L
            input.use { src ->
                destFile.outputStream().use { dst ->
                    val buffer = ByteArray(COPY_BUFFER_BYTES)
                    var read = src.read(buffer)
                    while (read >= 0) {
                        totalBytes += read
                        if (totalBytes > MAX_COPY_SIZE_BYTES) {
                            return@runCatching null
                        }
                        dst.write(buffer, 0, read)
                        read = src.read(buffer)
                    }
                }
            }
            Uri.fromFile(destFile).toString()
        }.getOrElse {
            runCatching { if (destFile.exists()) destFile.delete() }
            null
        }?.also { result ->
            // 途中で null 返却された場合に不完全なファイルを残さない
            if (result.isEmpty() && destFile.exists()) {
                runCatching { destFile.delete() }
            }
        } ?: run {
            runCatching { if (destFile.exists()) destFile.delete() }
            null
        }
    }

    /**
     * `activeRecords` の `videoUri` から参照されなくなった `form_check_videos` 配下のファイルを削除する。
     */
    suspend fun cleanupOrphanedVideos(
        context: Context,
        activeRecords: List<FormCheckRecord>
    ) = cleanupOrphanedVideos(context.filesDir, activeRecords)

    /**
     * `activeRecords` の `videoUri` から参照されなくなった `filesDir/form_check_videos` 配下のファイルを削除する。
     */
    suspend fun cleanupOrphanedVideos(
        filesDir: File,
        activeRecords: List<FormCheckRecord>
    ) = withContext(Dispatchers.IO) {
        val dir = File(filesDir, DIR_NAME)
        if (!dir.exists() || !dir.isDirectory) return@withContext

        val activePaths = activeRecords.mapNotNull { rec ->
            runCatching {
                val uri = Uri.parse(rec.videoUri)
                if (uri.scheme == "file") uri.path?.let { File(it).canonicalPath } else null
            }.getOrNull()
        }.toSet()

        dir.listFiles()?.forEach { file ->
            val canonical = runCatching { file.canonicalPath }.getOrNull()
            if (file.isFile && canonical != null && canonical !in activePaths) {
                runCatching { file.delete() }
            }
        }
    }

    /**
     * 動画 URI が再生候補として有効か判定する。
     * - 空文字なら `false`
     * - `file://` スキームの場合はローカルファイルの実在を確認し、存在しなければ `false`
     * - それ以外（`content://` 等）は `true` を返し、ExoPlayer 側のエラーハンドリングに委ねる
     */
    fun isVideoUriAvailable(videoUri: String): Boolean {
        if (videoUri.isBlank()) return false
        val uri = runCatching { Uri.parse(videoUri) }.getOrNull() ?: return false
        if (uri.scheme?.equals("file", ignoreCase = true) == true) {
            val path = uri.path
            if (path.isNullOrBlank()) return false
            return runCatching {
                val file = File(path)
                file.exists() && file.isFile
            }.getOrDefault(false)
        }
        return true
    }

    private fun isAlreadyInAppStorage(uri: Uri, dir: File): Boolean {
        if (uri.scheme != "file") return false
        val path = uri.path ?: return false
        return runCatching {
            val dirCanonical = dir.canonicalPath + File.separator
            File(path).canonicalPath.startsWith(dirCanonical)
        }.getOrDefault(false)
    }

    private fun queryFileSize(context: Context, uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val colIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (colIdx >= 0 && !cursor.isNull(colIdx)) cursor.getLong(colIdx) else null
                } else {
                    null
                }
            }
    }.getOrNull()
}
