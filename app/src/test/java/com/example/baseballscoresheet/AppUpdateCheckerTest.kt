package com.example.baseballscoresheet

import com.example.baseballscoresheet.data.AppUpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun isNewerVersion_comparesSemVerIntegersProperly() {
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.0", "1.0.1"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.9", "1.0.10"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.9", "1.1.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.9.9", "2.0.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.0.0", "v1.0.1"))
    }

    @Test
    fun isNewerVersion_returnsFalseForEqualDowngradeOrInvalid() {
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.0", "1.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.10", "1.0.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.0", ""))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.0", "1.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.1", "1.0.1-beta"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.0", "1.0.1-beta"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.0", "abc"))
        assertFalse(AppUpdateChecker.isNewerVersion("invalid", "1.0.1"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.0", "１.２.３"))
    }

    @Test
    fun isNewerVersion_handlesTwoSegmentAndBuildMetadata() {
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.0", "1.1"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.0", "1.0.1+build.42"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.1", "1.0.1+build.99"))
    }

    @Test
    fun sanitizeReleaseUrl_allowsOnlyHttpsUrlsWithAllowedPrefix() {
        val allowedPrefix = "https://github.com/example-owner/example-repo/"
        val fallbackUrl = "https://github.com/example-owner/example-repo/releases/latest"

        val validTagUrl = "https://github.com/example-owner/example-repo/releases/tag/v1.1.0"
        assertEquals(
            validTagUrl,
            AppUpdateChecker.sanitizeReleaseUrl(validTagUrl, allowedPrefix, fallbackUrl)
        )
        assertEquals(
            fallbackUrl,
            AppUpdateChecker.sanitizeReleaseUrl("  $fallbackUrl  ", allowedPrefix, fallbackUrl)
        )

        // 不正・外部ドメイン・HTTP・null・空文字はすべて fallbackUrl へフォールバック
        assertEquals(
            fallbackUrl,
            AppUpdateChecker.sanitizeReleaseUrl(null, allowedPrefix, fallbackUrl)
        )
        assertEquals(
            fallbackUrl,
            AppUpdateChecker.sanitizeReleaseUrl("", allowedPrefix, fallbackUrl)
        )
        assertEquals(
            fallbackUrl,
            AppUpdateChecker.sanitizeReleaseUrl("   ", allowedPrefix, fallbackUrl)
        )
        assertEquals(
            fallbackUrl,
            AppUpdateChecker.sanitizeReleaseUrl(
                "http://github.com/example-owner/example-repo/releases/latest",
                allowedPrefix,
                fallbackUrl
            )
        )
        assertEquals(
            fallbackUrl,
            AppUpdateChecker.sanitizeReleaseUrl(
                "https://evil.example.com/example-owner/example-repo/releases/latest",
                allowedPrefix,
                fallbackUrl
            )
        )
        assertEquals(
            fallbackUrl,
            AppUpdateChecker.sanitizeReleaseUrl(
                "https://github.com/example-owner/other-repo/releases/latest",
                allowedPrefix,
                fallbackUrl
            )
        )
        assertEquals(
            fallbackUrl,
            AppUpdateChecker.sanitizeReleaseUrl(
                "javascript:alert(1)",
                allowedPrefix,
                fallbackUrl
            )
        )
    }

    @Test
    fun buildConfigUpdateUrls_areHttpsAndPointToSameRepository() {
        val versionUrl = BuildConfig.VERSION_CHECK_URL
        val releasesUrl = BuildConfig.RELEASES_URL
        val allowedPrefix = BuildConfig.ALLOWED_RELEASE_URL_PREFIX

        assertTrue("VERSION_CHECK_URL must be HTTPS: $versionUrl", versionUrl.startsWith("https://"))
        assertTrue("RELEASES_URL must be HTTPS: $releasesUrl", releasesUrl.startsWith("https://"))
        assertTrue("ALLOWED_RELEASE_URL_PREFIX must be HTTPS: $allowedPrefix", allowedPrefix.startsWith("https://"))

        assertTrue(
            "RELEASES_URL must start with ALLOWED_RELEASE_URL_PREFIX",
            releasesUrl.startsWith(allowedPrefix)
        )
        val repoMatch = Regex("""^https://github\.com/([^/]+)/([^/]+)/$""").matchEntire(allowedPrefix)
        assertTrue("ALLOWED_RELEASE_URL_PREFIX must be a GitHub repo root URL: $allowedPrefix", repoMatch != null)
        val owner = repoMatch?.groupValues?.get(1).orEmpty()
        val repo = repoMatch?.groupValues?.get(2).orEmpty()
        assertEquals(
            "https://$owner.github.io/$repo/version.json",
            versionUrl
        )
        assertEquals(
            "https://github.com/$owner/$repo/releases/latest",
            releasesUrl
        )
    }
}
