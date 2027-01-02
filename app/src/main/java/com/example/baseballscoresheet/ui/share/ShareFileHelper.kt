package com.example.baseballscoresheet.ui.share

import com.example.baseballscoresheet.ui.components.AppToast
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.baseballscoresheet.util.SecurityUtils
import java.io.File
import java.io.FileOutputStream

/**
 * 画像・ファイル・テキストの保存・クリップボードコピー・Android 共有インテント発行を共通化するヘルパー。
 */
object ShareFileHelper {

    private const val SHARED_ROOT_DIR = "shared"
    private const val DEFAULT_CLEANUP_MAX_AGE_MS = 24L * 60L * 60L * 1000L
    const val MAX_BITMAP_DIM = 8192
    const val MAX_BITMAP_PIXELS = 8_000_000L

    /**
     * OOM / Canvas 上限回避のため、最大辺 [maxDim]・最大総画素数 [maxPixels] に収まる縮小スケールを算出する。
     */
    fun computeSafeBitmapScale(
        rawWidth: Int,
        rawHeight: Int,
        maxDim: Int = MAX_BITMAP_DIM,
        maxPixels: Long = MAX_BITMAP_PIXELS
    ): Float {
        if (rawWidth <= 0 || rawHeight <= 0) return 1f
        val dimScale = minOf(maxDim.toFloat() / rawWidth.toFloat(), maxDim.toFloat() / rawHeight.toFloat(), 1f)
        val totalPixels = rawWidth.toLong() * rawHeight.toLong()
        val pixelScale = if (totalPixels > maxPixels) {
            kotlin.math.sqrt(maxPixels.toDouble() / totalPixels.toDouble()).toFloat()
        } else {
            1f
        }
        return minOf(dimScale, pixelScale).coerceIn(0.01f, 1f)
    }

    fun fileProviderAuthority(context: Context): String = "${context.packageName}.fileprovider"

    /**
     * `cacheDir/shared/<subDir>` 配下に安全なファイル名でファイルを作成する。
     * サニタイズと正規パス境界検証を行い、パストラバーサルを防止する。
     */
    fun createSharedFile(
        context: Context,
        subDir: String,
        rawFileName: String,
        extension: String = ""
    ): File = createSharedFileInBaseDir(
        baseCacheDir = context.cacheDir,
        subDir = subDir,
        rawFileName = rawFileName,
        extension = extension
    )

    internal fun createSharedFileInBaseDir(
        baseCacheDir: File,
        subDir: String,
        rawFileName: String,
        extension: String = ""
    ): File {
        val sharedRoot = File(baseCacheDir, SHARED_ROOT_DIR)
        val safeSubDir = ShareFormatUtils.sanitizeFileName(subDir, fallback = "misc", maxLength = 32)
        val targetDir = File(sharedRoot, safeSubDir)
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }
        require(SecurityUtils.isWithinDirectory(sharedRoot, targetDir)) {
            "Invalid shared directory boundary"
        }

        val normalizedExt = extension.trim().trimStart('.').lowercase()
        val safeExt = if (normalizedExt.isNotEmpty()) {
            ShareFormatUtils.sanitizeFileName(normalizedExt, fallback = "", maxLength = 12)
        } else {
            ""
        }
        val baseInput = if (safeExt.isNotEmpty() && rawFileName.lowercase().endsWith(".$safeExt")) {
            rawFileName.dropLast(safeExt.length + 1)
        } else {
            rawFileName
        }
        val safeBaseName = ShareFormatUtils.sanitizeFileName(baseInput, fallback = "export", maxLength = 80)
        val finalName = if (safeExt.isNotEmpty()) "$safeBaseName.$safeExt" else safeBaseName
        val file = File(targetDir, finalName)
        require(file.canonicalFile.parentFile == targetDir.canonicalFile) {
            "Invalid shared file path boundary"
        }
        return file
    }

    /**
     * `cacheDir/shared/` 配下で一定時間（デフォルト 24 時間）以上経過した一時ファイルを削除する。
     */
    fun cleanupOldSharedFiles(
        context: Context,
        maxAgeMs: Long = DEFAULT_CLEANUP_MAX_AGE_MS
    ) {
        val sharedRoot = File(context.cacheDir, SHARED_ROOT_DIR)
        cleanupOldFilesInDir(sharedRoot, System.currentTimeMillis(), maxAgeMs)
    }

    internal fun cleanupOldFilesInDir(
        rootDir: File,
        nowMs: Long,
        maxAgeMs: Long
    ) {
        if (!rootDir.exists() || !rootDir.isDirectory) return
        val cutoff = nowMs - maxAgeMs
        fun walkAndDelete(dir: File, isRoot: Boolean) {
            val dirModifiedBefore = dir.lastModified()
            val children = dir.listFiles() ?: return
            var deletedAnyChild = false
            for (child in children) {
                if (child.isDirectory) {
                    walkAndDelete(child, isRoot = false)
                    if (!child.exists()) deletedAnyChild = true
                } else {
                    val modified = child.lastModified()
                    if (modified in 1L..cutoff) {
                        if (runCatching { child.delete() }.getOrDefault(false)) {
                            deletedAnyChild = true
                        }
                    }
                }
            }
            val shouldRemoveEmptyDir = deletedAnyChild || dirModifiedBefore in 1L..cutoff
            if (!isRoot && shouldRemoveEmptyDir && (dir.listFiles()?.isEmpty() == true)) {
                runCatching { dir.delete() }
            }
        }
        walkAndDelete(rootDir, isRoot = true)
    }

    /**
     * Bitmap を一時キャッシュ（`cacheDir/shared/<cacheSubDir>`）へ PNG 書き出しして返す。
     */
    fun saveBitmapToCache(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        cacheSubDir: String = "shared_images"
    ): File? {
        return try {
            val file = createSharedFile(
                context = context,
                subDir = cacheSubDir,
                rawFileName = fileName,
                extension = "png"
            )
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            file
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Bitmap を一時キャッシュ（`cacheDir/shared/<cacheSubDir>`）へ PNG 書き出しし、
     * FileProvider 経由で共有インテントを発行する。
     */
    fun shareBitmap(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        chooserTitle: String = "画像を共有",
        subject: String? = null,
        text: String? = null,
        cacheSubDir: String = "shared_images"
    ): Boolean {
        val file = saveBitmapToCache(context, bitmap, fileName, cacheSubDir) ?: return false
        return shareFile(
            context = context,
            file = file,
            mimeType = "image/png",
            chooserTitle = chooserTitle,
            subject = subject,
            text = text
        )
    }

    /**
     * 任意のファイルを FileProvider 経由で共有インテント発行する。
     */
    fun shareFile(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String = "共有",
        subject: String? = null,
        text: String? = null,
        clipDataLabel: String? = null
    ): Boolean {
        return try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                fileProviderAuthority(context),
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                if (!clipDataLabel.isNullOrBlank()) {
                    clipData = ClipData.newRawUri(clipDataLabel, uri)
                }
                if (!subject.isNullOrBlank()) {
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                }
                if (!text.isNullOrBlank()) {
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * プレーンテキストを共有インテントで共有する。
     */
    fun sharePlainText(
        context: Context,
        text: String,
        chooserTitle: String = "テキストを共有",
        subject: String? = null
    ): Boolean {
        return try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                if (!subject.isNullOrBlank()) {
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                }
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * テキストをクリップボードへコピーし、必要に応じて Toast を表示する。
     */
    fun copyTextToClipboard(
        context: Context,
        label: String,
        text: String,
        toastMessage: String? = "クリップボードにコピーしました"
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        if (!toastMessage.isNullOrBlank()) {
            AppToast.show(toastMessage)
        }
    }

    /**
     * ギャラリー保存用に拡張子（例: .png）を保持しつつベース名のみをサニタイズ・短縮する。
     */
    internal fun buildSafeGalleryFileName(
        fileName: String,
        fallbackBase: String = "image",
        defaultExtension: String = ".png",
        maxBaseLength: Int = 56
    ): String {
        val trimmed = fileName.trim()
        val lastDot = trimmed.lastIndexOf('.')
        val hasExtension = lastDot >= 0 && lastDot < trimmed.length - 1
        val rawBase = if (hasExtension) trimmed.substring(0, lastDot) else trimmed
        val rawExt = if (hasExtension) trimmed.substring(lastDot + 1) else defaultExtension.removePrefix(".")
        val validExt = rawExt.takeIf { Regex("^[a-zA-Z0-9]{1,12}$").matches(it) }?.lowercase()
            ?: defaultExtension.removePrefix(".").ifBlank { "png" }
        val safeBase = ShareFormatUtils.sanitizeFileName(rawBase, maxLength = maxBaseLength, fallback = fallbackBase)
        return "$safeBase.$validExt"
    }

    /**
     * Bitmap を端末ギャラリー（Pictures/[relativeSubDir]）へ PNG 保存する。
     * API 29 (Android 10) 以上で WRITE_EXTERNAL_STORAGE 権限不要。
     * API 24〜28 では権限なしでは MediaStore 挿入に失敗する可能性があるため、
     * 画面側からは [saveBitmapToGalleryOrShareFallback] の利用を推奨する。
     */
    fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        relativeSubDir: String = "BaseballScoreSheet"
    ): Boolean {
        val safeFileName = buildSafeGalleryFileName(fileName)
        val safeSubDir = ShareFormatUtils.sanitizeFileName(relativeSubDir, fallback = "BaseballScoreSheet")
        var insertedUri: Uri? = null
        return try {
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safeFileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/$safeSubDir"
                    )
                }
            }
            val uri = context.contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            ) ?: return false
            insertedUri = uri
            val success = context.contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: false
            if (!success) {
                runCatching { context.contentResolver.delete(uri, null, null) }
            }
            success
        } catch (_: Exception) {
            insertedUri?.let { uri ->
                runCatching { context.contentResolver.delete(uri, null, null) }
            }
            false
        }
    }

    sealed class GallerySaveOutcome {
        data object SavedToGallery : GallerySaveOutcome()
        data object SharedFallback : GallerySaveOutcome()
        data object Failed : GallerySaveOutcome()
    }

    /**
     * API 29 以上はギャラリーへ直接 PNG 保存し、API 24〜28 では WRITE_EXTERNAL_STORAGE 不要な
     * FileProvider 共有シートへフォールバックする共通ヘルパー。
     */
    suspend fun saveBitmapToGalleryOrShareFallback(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        relativeSubDir: String = "BaseballScoreSheet",
        shareSubDir: String = "shared_images",
        chooserTitle: String = "画像を保存・共有"
    ): GallerySaveOutcome {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val rawBase = fileName.substringBeforeLast('.')
                val target = createSharedFile(
                    context = context,
                    subDir = shareSubDir,
                    rawFileName = rawBase,
                    extension = "png"
                )
                val ok = try {
                    java.io.FileOutputStream(target).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                } catch (_: Exception) {
                    runCatching { target.delete() }
                    false
                }
                if (ok) target else null
            } ?: return GallerySaveOutcome.Failed
            val shared = shareFile(
                context = context,
                file = file,
                mimeType = "image/png",
                chooserTitle = chooserTitle
            )
            return if (shared) GallerySaveOutcome.SharedFallback else GallerySaveOutcome.Failed
        }
        val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            saveBitmapToGallery(
                context = context,
                bitmap = bitmap,
                fileName = fileName,
                relativeSubDir = relativeSubDir
            )
        }
        return if (saved) GallerySaveOutcome.SavedToGallery else GallerySaveOutcome.Failed
    }

    /**
     * SAF (CreateDocument) 等で取得した Uri へ Bitmap を PNG 書き出しする。
     */
    fun saveBitmapToUri(
        context: Context,
        uri: Uri,
        bitmap: Bitmap
    ): Boolean {
        if (bitmap.isRecycled) return false
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: false
        } catch (_: Exception) {
            false
        }
    }
}
