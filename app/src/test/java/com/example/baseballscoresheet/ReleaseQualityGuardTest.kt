package com.example.baseballscoresheet

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseQualityGuardTest {
    private val main = File("src/main")

    private fun text(path: String) = File(main, path).readText()

    private fun productionKotlinFiles(): List<File> =
        File(main, "java").walkTopDown()
            .filter { file ->
                file.isFile &&
                    file.extension == "kt" &&
                    !file.path.replace('\\', '/').contains("/ui/icons/")
            }
            .toList()

    @Test
    fun mainActivity_usesApplicationSingletonRepository() {
        val src = text("java/com/example/baseballscoresheet/MainActivity.kt")
        assertFalse(src.contains("DefaultDataRepository("))
    }

    @Test
    fun manifest_permissionsAndNetworkUsage_areStrictlyRestricted() {
        val m = text("AndroidManifest.xml")
        assertTrue(m.contains("android:allowBackup=\"false\""))
        assertFalse(
            "Cleartext traffic must not be enabled in AndroidManifest.xml",
            m.contains("usesCleartextTraffic=\"true\"")
        )

        val permissionRegex = Regex("""<uses-permission\s+[^>]*android:name="([^"]+)"""")
        val declaredPermissions = permissionRegex.findAll(m).map { it.groupValues[1] }.toSet()
        val allowedPermissions = setOf(
            "android.permission.VIBRATE",
            "android.permission.INTERNET"
        )
        val unexpectedPermissions = declaredPermissions - allowedPermissions
        assertTrue(
            "Unexpected uses-permission found in AndroidManifest.xml: $unexpectedPermissions",
            unexpectedPermissions.isEmpty()
        )

        val httpUsers = productionKotlinFiles()
            .filter { it.readText().contains("HttpURLConnection") }
            .map { it.name }
        assertTrue(
            "HttpURLConnection is only allowed in AppUpdateChecker.kt, but found in: $httpUsers",
            httpUsers.all { it == "AppUpdateChecker.kt" }
        )
    }

    @Test
    fun drillImageHelper_hasNoUnboundedMapCache() {
        val src = text("java/com/example/baseballscoresheet/ui/drill/DrillImageHelper.kt")
        assertFalse(src.contains("mutableMapOf"))
    }

    @Test
    fun productionCode_hasNoDebugLogging() {
        val bad = Regex("""\bLog\.[dv]\(|\bprintln\(""")
        val hits = File(main, "java").walkTopDown()
            .filter { it.isFile && it.extension == "kt" && bad.containsMatchIn(it.readText()) }
            .map { it.name }.toList()
        assertTrue("debug logging found: $hits", hits.isEmpty())
    }

    @Test
    fun productionCode_hasNoLocaleLessStringFormat() {
        val bad = Regex("""\bString\.format\(\s*""" + "\"")
        val hits = productionKotlinFiles()
            .filter { bad.containsMatchIn(it.readText()) }
            .map { it.name }
        assertTrue("Locale-less String.format found: $hits", hits.isEmpty())
    }

    @Test
    fun productionCode_usesToastNotSnackbar() {
        val bad = Regex("""\bSnackbarHost\b|\bshowSnackbar\b""")
        val hits = productionKotlinFiles()
            .filter { bad.containsMatchIn(it.readText()) }
            .map { it.name }
        assertTrue("Snackbar usage found (use Toast instead): $hits", hits.isEmpty())
    }

    @Test
    fun productionCode_usesCalendarDatePickerDialog() {
        val hits = productionKotlinFiles()
            .filter { it.readText().contains("android.app.DatePickerDialog") }
            .map { it.name }
        assertTrue("android.app.DatePickerDialog found (use CalendarDatePickerDialog instead): $hits", hits.isEmpty())
    }

    @Test
    fun productionCode_nonNullAssertionDoesNotGrow() {
        val nonNullRegex = Regex("""!!""")
        var totalCount = 0
        val breakdown = mutableListOf<String>()
        for (file in productionKotlinFiles()) {
            val count = file.readLines()
                .map { it.trim() }
                .filter { line ->
                    line.isNotEmpty() &&
                        !line.startsWith("//") &&
                        !line.startsWith("/*") &&
                        !line.startsWith("*")
                }
                .sumOf { line ->
                    val codePart = line.substringBefore("//")
                    nonNullRegex.findAll(codePart).count()
                }
            if (count > 0) {
                totalCount += count
                breakdown.add("${file.name}:$count")
            }
        }
        assertTrue(
            "Non-null assertions (!!) exceeded limit 20: total=$totalCount ($breakdown)",
            totalCount <= 20
        )
    }

    @Test
    fun productionCode_noFileExceeds2000Lines() {
        val maxLines = 2000
        val oversized = productionKotlinFiles()
            .map { it.name to it.readLines().size }
            .filter { (_, lines) -> lines > maxLines }
        assertTrue(
            "Production Kotlin files exceeding $maxLines lines: $oversized",
            oversized.isEmpty()
        )
    }

    @Test
    fun productionCode_hasNoDisallowedNetworkApiUsage() {
        val networkApiRegex = Regex("""\b(openConnection|OkHttp|Retrofit|Ktor|Socket)\b""")
        val hits = productionKotlinFiles()
            .filter { it.name != "AppUpdateChecker.kt" }
            .filter { networkApiRegex.containsMatchIn(it.readText()) }
            .map { it.name }
        assertTrue(
            "Disallowed network API usage found outside AppUpdateChecker.kt: $hits",
            hits.isEmpty()
        )
    }

    @Test
    fun mainSourcesAndResources_haveNoHardcodedSecretsOrLegacyHandle() {
        val secretRegex = Regex("""\b(storePassword|keyPassword|API_KEY|api_key|SECRET_KEY|secret_key)\b""")
        val legacyHandle = "iwatatakeru"
        val scanTargets = listOf(File(main, "java"), File(main, "res"))
            .filter { it.exists() }
            .flatMap { dir ->
                dir.walkTopDown()
                    .filter { it.isFile && it.extension in setOf("kt", "java", "xml") }
                    .toList()
            }

        val secretHits = scanTargets
            .filter { secretRegex.containsMatchIn(it.readText()) }
            .map { it.relativeTo(main).path.replace('\\', '/') }
        assertTrue("Hardcoded secret pattern found: $secretHits", secretHits.isEmpty())

        val handleHits = scanTargets
            .filter { it.readText().contains(legacyHandle, ignoreCase = true) }
            .map { it.relativeTo(main).path.replace('\\', '/') }
        assertTrue("Legacy handle '$legacyHandle' found: $handleHits", handleHits.isEmpty())
    }
}
