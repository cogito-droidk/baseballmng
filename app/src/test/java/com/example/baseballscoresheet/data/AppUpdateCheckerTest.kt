package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun isNewerVersion_comparesMajorMinorPatchAndPrefixes() {
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.0", "2.0.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.2.0", "1.3.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.2.3", "1.2.4"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.2.9", "1.2.10"))

        // 同値・ダウングレードは false
        assertFalse(AppUpdateChecker.isNewerVersion("1.2.3", "1.2.3"))
        assertFalse(AppUpdateChecker.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.3.0", "1.2.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.2.4", "1.2.3"))

        // v/V プレフィックス、前後空白、2セグメント表記、ビルドメタデータ
        assertTrue(AppUpdateChecker.isNewerVersion("v1.2", "V1.2.1"))
        assertFalse(AppUpdateChecker.isNewerVersion("  v1.2.0+build.1 ", "1.2+build.99"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.2+abc", "1.2.1+def"))
    }

    @Test
    fun isNewerVersion_followsSemVerPreReleasePrecedence() {
        // SemVer 2.0.0 §11.4 標準順序:
        // 1.0.0-alpha < 1.0.0-alpha.1 < 1.0.0-alpha.beta < 1.0.0-beta < 1.0.0-beta.2 < 1.0.0-beta.11 < 1.0.0-rc.1 < 1.0.0
        val ordered = listOf(
            "1.0.0-alpha",
            "1.0.0-alpha.1",
            "1.0.0-alpha.beta",
            "1.0.0-beta",
            "1.0.0-beta.2",
            "1.0.0-beta.11",
            "1.0.0-rc.1",
            "1.0.0"
        )
        for (i in ordered.indices) {
            assertFalse("same version ${ordered[i]}", AppUpdateChecker.isNewerVersion(ordered[i], ordered[i]))
            for (j in i + 1 until ordered.size) {
                assertTrue("${ordered[j]} > ${ordered[i]}", AppUpdateChecker.isNewerVersion(ordered[i], ordered[j]))
                assertFalse("${ordered[i]} > ${ordered[j]}", AppUpdateChecker.isNewerVersion(ordered[j], ordered[i]))
            }
        }
    }

    @Test
    fun isNewerVersion_rejectsMalformedVersions() {
        val invalidVersions = listOf(
            "",
            "   ",
            "1",
            "1.2.3.4",
            "1.2.x",
            "1.-2.3",
            "1.2.3-",
            "1.2.3-   ",
            "1.0.0-01",
            "1.0.0-alpha.01",
            "999999999999.0.0",
            "vv1.2.3",
            "1..2"
        )
        for (bad in invalidVersions) {
            assertFalse("invalid current=$bad", AppUpdateChecker.isNewerVersion(bad, "2.0.0"))
            assertFalse("invalid latest=$bad", AppUpdateChecker.isNewerVersion("1.0.0", bad))
        }
    }

    @Test
    fun sanitizeReleaseUrl_acceptsValidAllowedHttpsUrls() {
        val prefix = "https://github.com/example/baseballscore/releases/"
        val fallback = "https://github.com/example/baseballscore/releases"

        assertEquals(
            "https://github.com/example/baseballscore/releases/tag/v1.2.0",
            AppUpdateChecker.sanitizeReleaseUrl(
                "  https://github.com/example/baseballscore/releases/tag/v1.2.0  ",
                allowedPrefix = prefix,
                fallbackUrl = fallback
            )
        )
        assertEquals(
            "https://github.com/example/baseballscore/releases/latest",
            AppUpdateChecker.sanitizeReleaseUrl(
                "https://github.com/example/baseballscore/releases/latest",
                allowedPrefix = prefix,
                fallbackUrl = fallback
            )
        )
    }

    @Test
    fun sanitizeReleaseUrl_rejectsUnsafeOrOutOfScopeUrls() {
        val prefix = "https://github.com/example/baseballscore/releases/"
        val fallback = "https://github.com/example/baseballscore/releases"

        val rejected = listOf(
            null,
            "",
            "   ",
            "http://github.com/example/baseballscore/releases/tag/v1.2.0", // http 不可
            "https://evil.com/example/baseballscore/releases/tag/v1.2.0", // 別ホスト
            "https://github.com/other/repo/releases/tag/v1.2.0",          // プレフィックス不一致
            "https://github.com/example/baseballscore/releases/../other", // .. 含み
            "https://github.com/example/baseballscore/releases/%2e%2e/other", // %2e 含み
            "https://github.com/example/baseballscore/releases/%2E%2E/other", // 大文字 %2E
            "https://github.com/example/baseballscore/releases/tag/v1\nHeader:x", // 制御文字
            "https://github.com/example/baseballscore/releases/tag/v1\u0000", // NUL
            "javascript:alert(1)",
            "not a valid uri [::"
        )
        for (url in rejected) {
            assertEquals(
                "should fallback for url=$url",
                fallback,
                AppUpdateChecker.sanitizeReleaseUrl(url, allowedPrefix = prefix, fallbackUrl = fallback)
            )
        }

        // allowedPrefix が空白なら常に fallback
        assertEquals(
            fallback,
            AppUpdateChecker.sanitizeReleaseUrl(
                "https://github.com/example/baseballscore/releases/tag/v1.2.0",
                allowedPrefix = "   ",
                fallbackUrl = fallback
            )
        )
    }

    @Test
    fun shouldShowWhatsNew_onlyShowsOnFirstLaunchAfterUpdate() {
        assertFalse(AppUpdateChecker.shouldShowWhatsNew(lastSeenVersion = "", currentVersion = "1.5.0", hasNotes = true))
        assertFalse(AppUpdateChecker.shouldShowWhatsNew(lastSeenVersion = "1.5.0", currentVersion = "1.5.0", hasNotes = true))
        assertFalse(AppUpdateChecker.shouldShowWhatsNew(lastSeenVersion = "1.4.0", currentVersion = "1.5.0", hasNotes = false))
        assertTrue(AppUpdateChecker.shouldShowWhatsNew(lastSeenVersion = "1.4.0", currentVersion = "1.5.0", hasNotes = true))
    }

    @Test
    fun parseUpdatePayload_handlesNullSummaryInvalidJsonAndMalformedVersion() {
        val nullSummary = AppUpdateChecker.parseUpdatePayload(
            """{"latestVersion":"2.0.0","releaseUrl":"https://github.com/cogito-droidk/baseballmng/releases/tag/v2.0.0","summary":null}"""
        )
        assertEquals("2.0.0", nullSummary?.latestVersion)
        assertEquals("", nullSummary?.summary)

        assertEquals(null, AppUpdateChecker.parseUpdatePayload("{not json"))
        assertEquals(null, AppUpdateChecker.parseUpdatePayload("""{"latestVersion":"invalid"}"""))
        assertEquals(null, AppUpdateChecker.parseUpdatePayload("""{"latestVersion":""}"""))
    }
}
