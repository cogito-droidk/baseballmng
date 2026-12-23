package com.example.baseballscoresheet.util

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * 外部入力のサイズ超過を表す例外。
 */
class InputSizeLimitExceededException(
    val maxBytes: Long,
    message: String = "ファイルサイズが上限（${maxBytes / (1024 * 1024)}MB）を超えています"
) : IllegalArgumentException(message)

/**
 * セキュリティ関連の共通検証・読み込みユーティリティ（JVM 単体テスト可能）。
 */
object SecurityUtils {

    private val ALLOWED_URL_SCHEMES = setOf("http", "https")

    /**
     * 外部起動・保存を許可する URL（http / https スキームかつホスト名あり）かどうかを検証する。
     */
    fun isAllowedExternalUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
            if (scheme !in ALLOWED_URL_SCHEMES) return false
            !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    /**
     * 最大バイト数上限付きで InputStream をバイト配列として読み込む。
     * 上限を超過した場合は [InputSizeLimitExceededException] をスローする。
     */
    fun readBytesWithLimit(inputStream: InputStream, maxBytes: Long): ByteArray {
        require(maxBytes > 0L) { "maxBytes must be positive" }
        val buffer = ByteArray(8 * 1024)
        val output = ByteArrayOutputStream()
        var total = 0L
        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw InputSizeLimitExceededException(maxBytes)
            }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    /**
     * 最大バイト数上限付きで InputStream を UTF-8 テキストとして読み込む。
     * 上限を超過した場合は [InputSizeLimitExceededException] をスローする。
     */
    fun readTextWithLimit(inputStream: InputStream, maxBytes: Long): String {
        return String(readBytesWithLimit(inputStream, maxBytes), StandardCharsets.UTF_8)
    }

    /**
     * 最大バイト数上限付きで InputStream を読み込み、UTF-8 厳密デコードを試みて
     * 不正バイト列があれば MS932（Shift-JIS）へフォールバックして返す。
     */
    fun readTextAutoCharsetWithLimit(inputStream: InputStream, maxBytes: Long): String {
        return decodeTextAutoCharset(readBytesWithLimit(inputStream, maxBytes))
    }

    /**
     * バイト列を UTF-8 厳密検証（CodingErrorAction.REPORT）でデコードし、
     * 失敗した場合は MS932（Shift-JIS）へフォールバックする。
     */
    fun decodeTextAutoCharset(bytes: ByteArray): String {
        return try {
            val decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
            decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: java.nio.charset.CharacterCodingException) {
            String(bytes, java.nio.charset.Charset.forName("MS932"))
        }
    }

    /**
     * [targetFile] の正規パスが [parentDir] の直下にあることを検証する（パストラバーサル防止）。
     */
    fun isDirectChildOf(parentDir: File, targetFile: File): Boolean {
        return try {
            targetFile.canonicalFile.parentFile == parentDir.canonicalFile
        } catch (_: Exception) {
            false
        }
    }

    /**
     * [targetFile] の正規パスが [baseDir] 配下にあることを検証する（パストラバーサル防止）。
     */
    fun isWithinDirectory(baseDir: File, targetFile: File): Boolean {
        return try {
            val basePath = baseDir.canonicalFile.path
            val targetPath = targetFile.canonicalFile.path
            targetPath == basePath || targetPath.startsWith(basePath + File.separator)
        } catch (_: Exception) {
            false
        }
    }
}
