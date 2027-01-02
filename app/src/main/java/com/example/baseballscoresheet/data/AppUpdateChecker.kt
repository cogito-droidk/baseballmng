package com.example.baseballscoresheet.data

import android.content.Context
import com.example.baseballscoresheet.BuildConfig
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class AppUpdatePayload(
    val latestVersion: String = "",
    val releaseUrl: String? = null,
    val summary: String? = null
)

data class AppUpdateInfo(
    val latestVersion: String,
    val releaseUrl: String,
    val summary: String
)

sealed class AppUpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateCheckResult()
    data object UpToDate : AppUpdateCheckResult()
    data object Failed : AppUpdateCheckResult()
}

/**
 * GitHub Pages 上の version.json を参照して新バージョン有無を確認する軽量チェッカー。
 * 外部通信ライブラリを使わず HttpURLConnection と kotlinx.serialization のみで完結する。
 */
object AppUpdateChecker {
    private const val PREFS_NAME = "app_update_checker"
    private const val KEY_LAST_CHECKED_EPOCH_MS = "last_checked_epoch_ms"
    private const val KEY_CACHED_LATEST_VERSION = "cached_latest_version"
    private const val KEY_CACHED_RELEASE_URL = "cached_release_url"
    private const val KEY_CACHED_SUMMARY = "cached_summary"
    private const val KEY_DISMISSED_VERSION = "dismissed_version"
    private const val KEY_LAST_SEEN_VERSION = "last_seen_app_version"

    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val READ_TIMEOUT_MS = 4_000
    private const val MAX_RESPONSE_BYTES = 16 * 1024
    private const val CACHE_TTL_MS = 24L * 60L * 60L * 1000L

    private val releaseNotesByVersion: Map<String, List<String>> = mapOf(
        "1.5.0" to listOf(
            "練習メニューの「2班分け」からワンタップで戦力均等分けができるようになりました。",
            "走塁計測の自己ベストを選手の走力能力値へ反映する連携を接続しました。",
            "更新通知バナーを1行表示に簡素化し、更新後の初回起動時のみ更新内容を表示します。",
            "画面回転時の入力・計測状態保持やダークモード表示、UI表記の統一を改善しました。"
        )
    )

    fun currentReleaseNotes(versionName: String): List<String> {
        val normalized = versionName.trim().removePrefix("v").removePrefix("V")
        return releaseNotesByVersion[normalized].orEmpty()
    }

    /**
     * 更新後の初回起動のみ更新内容ダイアログを表示する判定（純粋関数）。
     * 初回新規インストール（lastSeenVersion が空）ではダイアログを出さず記録のみ行う。
     */
    fun shouldShowWhatsNew(
        lastSeenVersion: String,
        currentVersion: String,
        hasNotes: Boolean
    ): Boolean {
        val last = lastSeenVersion.trim()
        val cur = currentVersion.trim()
        return hasNotes && last.isNotEmpty() && cur.isNotEmpty() && last != cur
    }

    fun getLastSeenVersion(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_SEEN_VERSION, "")
            .orEmpty()

    fun markVersionSeen(context: Context, versionName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_SEEN_VERSION, versionName.trim())
            .apply()
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * SemVer（X.Y.Z）を整数比較し、latest が current より新しい場合のみ true を返す。
     * 同値・ダウングレード・不正形式の文字列は false を返す。
     */
    fun isNewerVersion(current: String, latest: String): Boolean {
        val cur = parseSemVer(current) ?: return false
        val lat = parseSemVer(latest) ?: return false
        if (lat.major != cur.major) return lat.major > cur.major
        if (lat.minor != cur.minor) return lat.minor > cur.minor
        if (lat.patch != cur.patch) return lat.patch > cur.patch
        // 同一番号なら安定版（preRelease == null）がプレリリースより新しい
        return when {
            cur.preRelease == null && lat.preRelease != null -> false
            cur.preRelease != null && lat.preRelease == null -> true
            cur.preRelease != null && lat.preRelease != null -> comparePreRelease(lat.preRelease, cur.preRelease) > 0
            else -> false
        }
    }

    /** SemVer 2.0.0 §11.4 に準拠してプレリリース識別子を比較する（a > b なら正、a < b なら負、同値なら 0）。 */
    private fun comparePreRelease(a: String, b: String): Int {
        val aParts = a.split('.')
        val bParts = b.split('.')
        val minLen = minOf(aParts.size, bParts.size)
        for (i in 0 until minLen) {
            val ai = aParts[i]
            val bi = bParts[i]
            if (ai == bi) continue
            val aNum = ai.all { it.isDigit() } && ai.isNotEmpty()
            val bNum = bi.all { it.isDigit() } && bi.isNotEmpty()
            return when {
                aNum && bNum -> {
                    val aInt = ai.toBigInteger()
                    val bInt = bi.toBigInteger()
                    aInt.compareTo(bInt)
                }
                aNum -> -1 // 数字のみの識別子は非数字識別子より低い優先度
                bNum -> 1
                else -> ai.compareTo(bi)
            }
        }
        return aParts.size.compareTo(bParts.size)
    }

    /**
     * releaseUrl が許可プレフィックス（HTTPS）で始まる場合のみ採用し、それ以外は fallbackUrl を返す。
     */
    fun sanitizeReleaseUrl(
        url: String?,
        allowedPrefix: String = BuildConfig.ALLOWED_RELEASE_URL_PREFIX,
        fallbackUrl: String = BuildConfig.RELEASES_URL
    ): String {
        val candidate = url?.trim().orEmpty()
        if (candidate.isEmpty() || allowedPrefix.isBlank()) return fallbackUrl
        if (candidate.any { it.isISOControl() }) return fallbackUrl
        if (candidate.contains("..") || candidate.lowercase(java.util.Locale.ROOT).contains("%2e")) {
            return fallbackUrl
        }
        return try {
            val baseUri = java.net.URI(allowedPrefix.trim()).normalize()
            val candUri = java.net.URI(candidate).normalize()
            if (candUri.scheme?.lowercase(java.util.Locale.ROOT) != "https") return fallbackUrl
            if (baseUri.host.isNullOrBlank() || !candUri.host.equals(baseUri.host, ignoreCase = true)) {
                return fallbackUrl
            }
            val normalizedCandidate = candUri.toString()
            val normalizedPrefix = baseUri.toString()
            if (!normalizedCandidate.startsWith(normalizedPrefix)) return fallbackUrl
            normalizedCandidate
        } catch (_: Exception) {
            fallbackUrl
        }
    }

    fun isVersionDismissed(context: Context, version: String): Boolean {
        val trimmed = version.trim()
        if (trimmed.isEmpty()) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dismissed = prefs.getString(KEY_DISMISSED_VERSION, null)?.trim().orEmpty()
        return dismissed == trimmed
    }

    fun dismissVersion(context: Context, version: String) {
        val trimmed = version.trim()
        if (trimmed.isEmpty()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_DISMISSED_VERSION, trimmed).apply()
    }

    /**
     * 最新バージョンを確認する。
     * - forceRefresh = false かつ 24時間以内のキャッシュがあれば通信せずキャッシュから判定する。
     * - 404・オフライン・タイムアウト・パース失敗時は例外を投げず Failed を返す。
     */
    suspend fun checkForUpdate(
        context: Context,
        currentVersion: String = BuildConfig.VERSION_NAME,
        forceRefresh: Boolean = false
    ): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()

        if (!forceRefresh) {
            val lastChecked = prefs.getLong(KEY_LAST_CHECKED_EPOCH_MS, 0L)
            val cachedVersion = prefs.getString(KEY_CACHED_LATEST_VERSION, null)?.trim().orEmpty()
            if (lastChecked > 0L && (now - lastChecked) in 0L until CACHE_TTL_MS && cachedVersion.isNotEmpty()) {
                val cachedUrl = sanitizeReleaseUrl(prefs.getString(KEY_CACHED_RELEASE_URL, null))
                val cachedSummary = prefs.getString(KEY_CACHED_SUMMARY, null).orEmpty()
                return@withContext if (isNewerVersion(currentVersion, cachedVersion)) {
                    AppUpdateCheckResult.UpdateAvailable(
                        AppUpdateInfo(
                            latestVersion = cachedVersion,
                            releaseUrl = cachedUrl,
                            summary = cachedSummary
                        )
                    )
                } else {
                    AppUpdateCheckResult.UpToDate
                }
            }
        }

        val checkUrl = BuildConfig.VERSION_CHECK_URL
        if (!checkUrl.startsWith("https://")) {
            return@withContext AppUpdateCheckResult.Failed
        }

        var connection: HttpURLConnection? = null
        try {
            val allowedHost = runCatching { URL(checkUrl).host.lowercase(Locale.ROOT) }.getOrNull()
                ?: return@withContext AppUpdateCheckResult.Failed
            var currentUrl = checkUrl
            var statusCode = -1
            for (redirectCount in 0..3) {
                val opened = URL(currentUrl).openConnection()
                if (opened !is HttpURLConnection) {
                    return@withContext AppUpdateCheckResult.Failed
                }
                connection?.disconnect()
                connection = opened
                connection.requestMethod = "GET"
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Accept", "application/json")

                statusCode = connection.responseCode
                if (statusCode !in setOf(301, 302, 303, 307, 308)) {
                    break
                }
                if (redirectCount >= 3) return@withContext AppUpdateCheckResult.Failed
                val location = connection.getHeaderField("Location") ?: return@withContext AppUpdateCheckResult.Failed
                val nextUrl = URL(URL(currentUrl), location)
                val nextHost = nextUrl.host.lowercase(Locale.ROOT)
                val isAllowedHost = nextHost == allowedHost || nextHost == "github.com" || nextHost == "raw.githubusercontent.com"
                if (nextUrl.protocol != "https" || !isAllowedHost) {
                    return@withContext AppUpdateCheckResult.Failed
                }
                currentUrl = nextUrl.toString()
            }
            if (statusCode != HttpURLConnection.HTTP_OK) {
                return@withContext AppUpdateCheckResult.Failed
            }

            val activeConnection = connection ?: return@withContext AppUpdateCheckResult.Failed
            val body = readBoundedUtf8(activeConnection) ?: return@withContext AppUpdateCheckResult.Failed
            val info = parseUpdatePayload(body) ?: return@withContext AppUpdateCheckResult.Failed

            prefs.edit()
                .putLong(KEY_LAST_CHECKED_EPOCH_MS, now)
                .putString(KEY_CACHED_LATEST_VERSION, info.latestVersion)
                .putString(KEY_CACHED_RELEASE_URL, info.releaseUrl)
                .putString(KEY_CACHED_SUMMARY, info.summary)
                .apply()

            if (isNewerVersion(currentVersion, info.latestVersion)) {
                AppUpdateCheckResult.UpdateAvailable(info)
            } else {
                AppUpdateCheckResult.UpToDate
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Exception) {
            AppUpdateCheckResult.Failed
        } finally {
            connection?.disconnect()
        }
    }

    internal fun parseUpdatePayload(body: String): AppUpdateInfo? {
        val payload = runCatching { json.decodeFromString<AppUpdatePayload>(body) }.getOrNull() ?: return null
        val latestVersion = payload.latestVersion.trim()
        if (parseSemVer(latestVersion) == null) return null
        val safeUrl = sanitizeReleaseUrl(payload.releaseUrl)
        val summary = payload.summary.orEmpty().trim().take(200)
        return AppUpdateInfo(
            latestVersion = latestVersion,
            releaseUrl = safeUrl,
            summary = summary
        )
    }

    private fun readBoundedUtf8(connection: HttpURLConnection): String? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(2048)
        var totalBytes = 0
        connection.inputStream.use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                totalBytes += read
                if (totalBytes > MAX_RESPONSE_BYTES) {
                    return null
                }
                output.write(buffer, 0, read)
            }
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private data class SemVer(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val preRelease: String?
    )

    private val preReleaseRegex = Regex("^[0-9A-Za-z-]+(\\.[0-9A-Za-z-]+)*$")

    private fun parseSemVer(raw: String): SemVer? {
        val trimmed = raw.trim().replaceFirst(Regex("^[vV]"), "")
        val withoutBuild = trimmed.substringBefore('+')
        if (trimmed.contains('+')) {
            val buildMeta = trimmed.substringAfter('+')
            if (buildMeta.isBlank() || !preReleaseRegex.matches(buildMeta)) return null
        }
        val corePart = withoutBuild.substringBefore('-')
        val preRelease = if (withoutBuild.contains('-')) {
            val candidate = withoutBuild.substringAfter('-')
            val partsValid = candidate.isNotBlank() &&
                preReleaseRegex.matches(candidate) &&
                candidate.split('.').none { seg -> seg.length > 1 && seg.startsWith('0') && seg.all { it in '0'..'9' } }
            candidate.takeIf { partsValid } ?: return null
        } else {
            null
        }
        val parts = corePart.split(".")
        if (parts.size !in 2..3) return null
        val hasInvalidPart = parts.any { part ->
            val allDigits = part.isNotEmpty() && part.all { ch -> ch in '0'..'9' }
            val hasLeadingZero = part.length > 1 && part.startsWith('0')
            !allDigits || hasLeadingZero
        }
        if (hasInvalidPart) return null
        val major = parts[0].toIntOrNull() ?: return null
        val minor = parts[1].toIntOrNull() ?: return null
        val patch = if (parts.size == 3) (parts[2].toIntOrNull() ?: return null) else 0
        if (major < 0 || minor < 0 || patch < 0) return null
        return SemVer(major, minor, patch, preRelease)
    }
}
