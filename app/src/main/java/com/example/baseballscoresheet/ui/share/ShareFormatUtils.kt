package com.example.baseballscoresheet.ui.share

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 共有・エクスポート処理で共通利用する純粋ユーティリティ。
 * Android SDK に依存せず JVM 単体テストで直接検証可能。
 */
object ShareFormatUtils {

    private val ILLEGAL_FILENAME_CHARS = Regex("""[\\/:*?"<>|\r\n\t]+""")
    private val WHITESPACE_OR_MULTI_UNDERSCORE = Regex("""[\s_]+""")

    /**
     * ファイル名に使えない文字を除去・正規化し、安全なファイル名ベース文字列を返す。
     */
    fun sanitizeFileName(
        raw: String,
        fallback: String = "export",
        maxLength: Int = 60
    ): String {
        val cleaned = raw
            .trim()
            .replace(ILLEGAL_FILENAME_CHARS, "_")
            .replace(WHITESPACE_OR_MULTI_UNDERSCORE, "_")
            .trim('_', '.')
        if (cleaned.isEmpty()) return fallback
        val limit = maxLength.coerceAtLeast(1)
        return cleaned.take(limit).trimEnd('_', '.').ifEmpty { fallback }
    }

    /**
     * プレフィックス・タイトル・タイムスタンプ・拡張子から統一フォーマットのファイル名を生成する。
     */
    fun buildExportFileName(
        prefix: String,
        title: String = "",
        timestamp: String = "",
        extension: String = "png"
    ): String {
        val safePrefix = sanitizeFileName(prefix, fallback = "export", maxLength = 30)
        val safeTitle = if (title.isNotBlank()) sanitizeFileName(title, fallback = "", maxLength = 40) else ""
        val safeTimestamp = if (timestamp.isNotBlank()) sanitizeFileName(timestamp, fallback = "", maxLength = 24) else ""
        val base = listOf(safePrefix, safeTitle, safeTimestamp)
            .filter { it.isNotBlank() }
            .joinToString("_")
        val normalizedExt = extension.trim().trimStart('.').lowercase()
        return if (normalizedExt.isEmpty()) base else "$base.$normalizedExt"
    }

    /**
     * アスペクト比を維持したまま [maxWidth] x [maxHeight] 以内に収まる寸法を計算する。
     * 元サイズが既に範囲内の場合は拡大せずそのまま返す。
     */
    fun calculateScaledDimensions(
        srcWidth: Int,
        srcHeight: Int,
        maxWidth: Int,
        maxHeight: Int = Int.MAX_VALUE
    ): Pair<Int, Int> {
        if (srcWidth <= 0 || srcHeight <= 0 || maxWidth <= 0 || maxHeight <= 0) {
            return 0 to 0
        }
        if (srcWidth <= maxWidth && srcHeight <= maxHeight) {
            return srcWidth to srcHeight
        }
        val ratioW = maxWidth.toDouble() / srcWidth.toDouble()
        val ratioH = maxHeight.toDouble() / srcHeight.toDouble()
        val ratio = min(ratioW, ratioH)
        val targetW = (srcWidth * ratio).roundToInt().coerceIn(1, maxWidth)
        val targetH = (srcHeight * ratio).roundToInt().coerceIn(1, maxHeight)
        return targetW to targetH
    }

    /**
     * 基準サイズに品質倍率 [scale] を適用し、[maxDimension] を上限としてアスペクト比維持でクランプする。
     */
    fun calculateScaledSizeByFactor(
        baseWidth: Int,
        baseHeight: Int,
        scale: Float,
        maxDimension: Int = 4096
    ): Pair<Int, Int> {
        if (baseWidth <= 0 || baseHeight <= 0 || !scale.isFinite() || scale <= 0f || maxDimension <= 0) {
            return 0 to 0
        }
        val desiredW = (baseWidth * scale).roundToInt().coerceAtLeast(1)
        val desiredH = (baseHeight * scale).roundToInt().coerceAtLeast(1)
        return calculateScaledDimensions(
            srcWidth = desiredW,
            srcHeight = desiredH,
            maxWidth = maxDimension,
            maxHeight = maxDimension
        )
    }

    /**
     * 指定文字数を超える場合に省略記号を付与する（サロゲートペアを分断しないコードポイント単位）。
     */
    fun truncateWithEllipsis(
        text: String,
        maxChars: Int,
        ellipsis: String = "…"
    ): String {
        if (maxChars <= 0) return ""
        val codePointLen = text.codePointCount(0, text.length)
        if (codePointLen <= maxChars) return text
        val endOffset = text.offsetByCodePoints(0, maxChars)
        return text.substring(0, endOffset) + ellipsis
    }

    /**
     * 共有テキスト（タイトル・本文・ハッシュタグ）を整形する。
     */
    fun buildShareTextWithTag(
        title: String,
        hashtag: String? = null,
        extraBody: String? = null
    ): String {
        return buildList {
            val t = title.trim()
            if (t.isNotEmpty()) add(t)
            val body = extraBody?.trim().orEmpty()
            if (body.isNotEmpty()) add(body)
            val tag = hashtag?.trim().orEmpty()
            if (tag.isNotEmpty()) {
                add(if (tag.startsWith("#")) tag else "#$tag")
            }
        }.joinToString("\n")
    }
}
