package com.example.baseballscoresheet.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

internal data class StorageError(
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
internal class JsonFileStore(
    val baseDir: File
) {
    val storageJson = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
    }

    val exportJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private val fileLocks = ConcurrentHashMap<String, Any>()

    private val _lastError = MutableStateFlow<StorageError?>(null)
    val lastError: StateFlow<StorageError?> = _lastError.asStateFlow()

    fun file(name: String): File = File(baseDir, name)

    private fun lockFor(file: File): Any = fileLocks.computeIfAbsent(file.absolutePath) { Any() }

    private fun recordError(file: File, operation: String, quarantined: File? = null) {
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
                val content = file.readText()
                storageJson.decodeFromString<List<T>>(content)
            } catch (_: Exception) {
                val quarantined = quarantineCorruptedFile(file)
                recordError(file, "readList", quarantined)
                emptyList()
            }
        }
    }

    inline fun <reified T> writeList(file: File, data: List<T>): Boolean {
        return synchronized(lockFor(file)) {
            try {
                val content = storageJson.encodeToString(data)
                writeTextAtomically(file, content)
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
                val content = file.readText()
                storageJson.decodeFromString<T>(content)
            } catch (_: Exception) {
                val quarantined = quarantineCorruptedFile(file)
                recordError(file, "readObject", quarantined)
                null
            }
        }
    }

    inline fun <reified T> writeObject(file: File, data: T?): Boolean {
        return synchronized(lockFor(file)) {
            try {
                if (data == null) {
                    if (file.exists()) {
                        file.delete()
                    }
                } else {
                    val content = storageJson.encodeToString(data)
                    writeTextAtomically(file, content)
                }
                true
            } catch (_: Exception) {
                recordError(file, "writeObject")
                false
            }
        }
    }

    fun writeTextAtomically(target: File, content: String) {
        val parent = target.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val bytes = content.toByteArray(Charsets.UTF_8)
        val tmp = File(parent, "${target.name}.tmp")
        FileOutputStream(tmp).use { fos ->
            fos.write(bytes)
            fos.flush()
            fos.fd.sync()
        }
        if (tmp.renameTo(target)) {
            return
        }
        // Windows 等で既存ファイルへの renameTo が失敗する場合の安全フォールバック
        if (target.exists() && target.delete() && tmp.renameTo(target)) {
            return
        }
        FileOutputStream(target).use { fos ->
            fos.write(bytes)
            fos.flush()
            fos.fd.sync()
        }
        if (tmp.exists()) {
            tmp.delete()
        }
    }
}
