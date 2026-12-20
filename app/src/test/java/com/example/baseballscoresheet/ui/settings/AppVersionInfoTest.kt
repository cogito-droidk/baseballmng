package com.example.baseballscoresheet.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class AppVersionInfoTest {

    @Test
    fun format_releaseBuildWithDateAndRevision() {
        val info = AppVersionInfo(
            versionName = "1.0",
            versionCode = 42,
            buildDate = "2026-12-09",
            gitRevision = "a1b2c3d",
            buildType = "release"
        )

        assertEquals("ベボマネ v1.0 (build 42)", info.primaryLine)
        assertEquals("2026-12-09 版 ・ rev a1b2c3d", info.detailLine)
        assertEquals("ベボマネ v1.0 (build 42)\n2026-12-09 版 ・ rev a1b2c3d", info.copyText)
    }

    @Test
    fun format_debugBuildIncludesBuildTypeTag() {
        val info = AppVersionInfo(
            versionName = "1.0",
            versionCode = 1,
            buildDate = "2026-12-09",
            gitRevision = "deadbee",
            buildType = "debug"
        )

        assertEquals("ベボマネ v1.0 (build 1) [debug]", info.primaryLine)
        assertEquals("2026-12-09 版 ・ rev deadbee", info.detailLine)
    }

    @Test
    fun format_unknownRevisionOmitsRevisionPart() {
        val info = AppVersionInfo(
            versionName = "1.0",
            versionCode = 1,
            buildDate = "2026-12-09",
            gitRevision = "unknown",
            buildType = "release"
        )

        assertEquals("2026-12-09 版", info.detailLine)
    }
}
