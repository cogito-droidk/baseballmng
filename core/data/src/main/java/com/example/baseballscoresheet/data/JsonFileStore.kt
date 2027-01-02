package com.example.baseballscoresheet.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

data class StorageError(
    val fileName: String,
    val operation: String,
    val quarantinedFileName: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * 内部ストレージの JSON ファイル読み書きを共通化するストア基盤。
 * - ファイル単位の排他制御
 * - 一時ファイル経由のアトミック置換＋fd.sync()（minSdk 24 互換）
 * - 読み込み破損時の .corrupted.<epochMs> 自動退避とエラー通知
 * - 内部保存はコンパクト JSON で高速化（読み込みは ignoreUnknownKeys = true で既存整形 JSON と完全互換）
 */
class JsonFileStore(
    val baseDir: File
) {
    val storageJson = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    val exportJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val fileLocks = ConcurrentHashMap<String, Any>()

    private val _lastError = MutableStateFlow<StorageError?>(null)
    val lastError: StateFlow<StorageError?> = _lastError.asStateFlow()

    @PublishedApi
    internal val corruptedFiles: MutableSet<String> = ConcurrentHashMap.newKeySet<String>()

    fun file(name: String): File = File(baseDir, name)

    @PublishedApi
    internal fun lockFor(file: File): Any = fileLocks.computeIfAbsent(file.absolutePath) { Any() }

    @PublishedApi
    internal fun recordError(file: File, operation: String, quarantined: File? = null) {
        _lastError.value = StorageError(
            fileName = file.name,
            operation = operation,
            quarantinedFileName = quarantined?.name
        )
    }

    fun quarantineCorruptedFile(file: File): File? {
        if (!file.exists()) return null
        val parent = file.parentFile ?: baseDir
        val epochMs = System.currentTimeMillis()
        var target = File(parent, "${file.name}.corrupted.$epochMs")
        var suffix = 1
        while (target.exists()) {
            target = File(parent, "${file.name}.corrupted.${epochMs}_$suffix")
            suffix++
        }
        return try {
            if (file.renameTo(target)) {
                target
            } else {
                file.copyTo(target, overwrite = true)
                file.delete()
                target
            }
        } catch (_: Exception) {
            null
        }
    }

    inline fun <reified T> readList(file: File): List<T> {
        return synchronized(lockFor(file)) {
            if (!file.exists()) return emptyList()
            try {
                val content = file.readText().removePrefix("\uFEFF")
                if (content.isBlank()) return emptyList()
                storageJson.decodeFromString<List<T>>(content)
            } catch (_: Exception) {
                corruptedFiles.add(file.absolutePath)
                val quarantined = quarantineCorruptedFile(file)
                recordError(file, "readList", quarantined)
                emptyList()
            }
        }
    }

    inline fun <reified T> writeList(file: File, data: List<T>): Boolean {
        return synchronized(lockFor(file)) {
            if (data.isEmpty() && corruptedFiles.contains(file.absolutePath)) {
                recordError(file, "writeList_blocked_corrupted")
                return false
            }
            try {
                val content = storageJson.encodeToString(data)
                writeTextAtomically(file, content)
                corruptedFiles.remove(file.absolutePath)
                true
            } catch (_: Exception) {
                recordError(file, "writeList")
                false
            }
        }
    }

    inline fun <reified T> readObject(file: File): T? {
        return synchronized(lockFor(file)) {
            if (!file.exists()) return null
            try {
                val content = file.readText().removePrefix("\uFEFF")
                if (content.isBlank()) return null
                storageJson.decodeFromString<T>(content)
            } catch (_: Exception) {
                corruptedFiles.add(file.absolutePath)
                val quarantined = quarantineCorruptedFile(file)
                recordError(file, "readObject", quarantined)
                null
            }
        }
    }

    inline fun <reified T> writeObject(file: File, data: T?): Boolean {
        return synchronized(lockFor(file)) {
            if (data == null && corruptedFiles.contains(file.absolutePath)) {
                recordError(file, "writeObject_blocked_corrupted")
                return false
            }
            try {
                if (data == null) {
                    if (file.exists() && !file.delete()) {
                        throw java.io.IOException("Failed to delete file: ${file.name}")
                    }
                } else {
                    val content = storageJson.encodeToString(data)
                    writeTextAtomically(file, content)
                }
                corruptedFiles.remove(file.absolutePath)
                true
            } catch (_: Exception) {
                recordError(file, "writeObject")
                false
            }
        }
    }

    inline fun <reified T> commitList(
        file: File,
        state: MutableStateFlow<List<T>>,
        updated: List<T>
    ): Boolean {
        val ok = writeList(file, updated)
        if (ok) {
            state.value = updated
        }
        return ok
    }

    inline fun <reified T> commitObject(
        file: File,
        state: MutableStateFlow<T>,
        updated: T
    ): Boolean {
        val ok = writeObject(file, updated)
        if (ok) {
            state.value = updated
        }
        return ok
    }

    fun writeTextAtomically(target: File, content: String) {
        if (target.isDirectory) {
            throw java.io.IOException("Target path is a directory: ${target.name}")
        }
        val parent = target.parentFile ?: baseDir
        if (!parent.exists()) {
            parent.mkdirs()
        }
        val bytes = content.toByteArray(Charsets.UTF_8)
        val tmp = File.createTempFile("${target.name}.", ".tmp", parent)
        try {
            FileOutputStream(tmp).use { fos ->
                fos.write(bytes)
                fos.flush()
                fos.fd.sync()
            }
            if (tmp.renameTo(target)) {
                return
            }
            // Windows 等で既存ファイルへの renameTo が失敗する場合の安全なバックアップ経由置換（target.delete() しない）
            val backup = if (target.exists()) {
                File.createTempFile("${target.name}.", ".bak", parent)
            } else {
                null
            }
            if (backup != null) {
                backup.delete()
                if (!target.renameTo(backup)) {
                    throw java.io.IOException("Failed to move existing file to backup: ${target.name}")
                }
                if (tmp.renameTo(target)) {
                    backup.delete()
                    return
                } else {
                    val restored = backup.renameTo(target)
                    val msg = if (restored) {
                        "Failed to replace target file atomically: ${target.name}"
                    } else {
                        "Failed to replace target file atomically and failed to restore backup: ${target.name}"
                    }
                    throw java.io.IOException(msg)
                }
            }
            if (!tmp.renameTo(target)) {
                throw java.io.IOException("Failed to rename temp file to target: ${target.name}")
            }
        } finally {
            if (tmp.exists()) {
                tmp.delete()
            }
        }
    }
}
