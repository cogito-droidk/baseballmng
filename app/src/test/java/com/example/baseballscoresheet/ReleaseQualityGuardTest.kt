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

    @Test
    fun githubWorkflows_enforceSupplyChainGuards() {
        val workflowsDir = File("../.github/workflows")
        assertTrue("Workflows directory not found: ${workflowsDir.absolutePath}", workflowsDir.isDirectory)

        val workflowFiles = workflowsDir.listFiles()
            ?.filter { it.isFile && (it.extension == "yml" || it.extension == "yaml") }
            ?.sortedBy { it.name }
            .orEmpty()
        assertTrue("No workflow YAML files found in ${workflowsDir.path}", workflowFiles.isNotEmpty())

        val shaPinnedUsesRegex = Regex("""^[A-Za-z0-9_.-]+/[A-Za-z0-9_./-]+@[0-9a-f]{40}$""")
        val usesLineRegex = Regex("""^\s*(?:-\s*)?uses:\s*([^\s#]+)""")
        val checkoutUsesRegex = Regex("""^\s*(?:-\s*)?uses:\s*actions/checkout@""")
        val persistFalseRegex = Regex("""^\s*persist-credentials:\s*false(?:\s|#|$)""")
        val permissionsRegex = Regex("""^permissions:\s*""", RegexOption.MULTILINE)
        val timeoutRegex = Regex("""^\s+timeout-minutes:\s*[1-9]\d*(?:\s|#|$)""", RegexOption.MULTILINE)

        val violations = mutableListOf<String>()

        workflowFiles.forEach { file ->
            val content = file.readText()
            val lines = content.lines()

            if (!permissionsRegex.containsMatchIn(content)) {
                violations.add("${file.name}: missing top-level permissions declaration")
            }
            if (!timeoutRegex.containsMatchIn(content)) {
                violations.add("${file.name}: missing job-level timeout-minutes")
            }

            lines.forEachIndexed { idx, line ->
                val trimmed = line.trimStart()
                if (trimmed.startsWith("#")) return@forEachIndexed

                val usesMatch = usesLineRegex.find(line)
                if (usesMatch != null) {
                    val ref = usesMatch.groupValues[1]
                    if (!shaPinnedUsesRegex.matches(ref)) {
                        violations.add("${file.name}:${idx + 1}: uses not pinned to 40-char commit SHA: $ref")
                    }
                }

                if (checkoutUsesRegex.containsMatchIn(line)) {
                    val stepLines = mutableListOf<String>()
                    var j = idx + 1
                    while (j < lines.size) {
                        val next = lines[j]
                        if (next.trimStart().startsWith("- ") || next.trimStart().startsWith("permissions:")) {
                            break
                        }
                        stepLines.add(next)
                        j++
                    }
                    if (stepLines.none { persistFalseRegex.containsMatchIn(it) }) {
                        violations.add("${file.name}:${idx + 1}: actions/checkout missing persist-credentials: false")
                    }
                }
            }
        }

        assertTrue(
            "GitHub workflow supply-chain violations found:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }
}
