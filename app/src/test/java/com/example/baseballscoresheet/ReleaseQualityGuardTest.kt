package com.example.baseballscoresheet

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseQualityGuardTest {
    private val main = File("src/main")
    private val coreDataMain: File? = listOf(
        File("../core/data/src/main"),
        File("core/data/src/main")
    ).firstOrNull { it.isDirectory }

    private fun text(path: String) = File(main, path).readText()

    private fun productionKotlinFiles(): List<File> =
        listOfNotNull(File(main, "java"), coreDataMain?.let { File(it, "java") })
            .filter { it.isDirectory }
            .flatMap { dir ->
                dir.walkTopDown()
                    .filter { file ->
                        file.isFile &&
                            file.extension == "kt" &&
                            !file.path.replace('\\', '/').contains("/ui/icons/")
                    }
                    .toList()
            }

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
            "android.permission.INTERNET",
            "android.permission.RECORD_AUDIO"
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
        val hits = productionKotlinFiles()
            .filter { bad.containsMatchIn(it.readText()) }
            .map { it.name }
        assertTrue("debug logging found: $hits", hits.isEmpty())
    }

    @Test
    fun productionCode_hasNoLocaleLessStringFormat() {
        val formatCallRegex = Regex("""\bString\.format\(\s*([^\s,)]+)""")
        val hits = productionKotlinFiles()
            .filter { file ->
                val src = file.readText()
                formatCallRegex.findAll(src).any { match ->
                    val firstArg = match.groupValues[1]
                    !firstArg.startsWith("Locale.") && !firstArg.startsWith("java.util.Locale.")
                }
            }
            .map { it.name }
        assertTrue("Locale-less String.format found: $hits", hits.isEmpty())
    }

    @Test
    fun productionCode_usesToastNotSnackbar() {
        val badSnackbar = Regex("""\bSnackbarHost\b|\bshowSnackbar\b|\bSnackbar\(""")
        val snackbarHits = productionKotlinFiles()
            .filter { badSnackbar.containsMatchIn(it.readText()) }
            .map { it.name }
        assertTrue("Snackbar usage found (use AppToast instead): $snackbarHits", snackbarHits.isEmpty())

        val allowedToastFiles = setOf("AppToast.kt")
        val badToast = Regex("""\bToast\.makeText\b""")
        val toastHits = productionKotlinFiles()
            .filter { it.name !in allowedToastFiles }
            .filter { file ->
                file.readLines()
                    .map { it.substringBefore("//") }
                    .any { badToast.containsMatchIn(it) }
            }
            .map { it.name }
        assertTrue("Direct Toast.makeText usage found (use AppToast instead): $toastHits", toastHits.isEmpty())
    }

    @Test
    fun productionCode_shareBitmapOnlyCalledFromAllowedShareComponents() {
        val allowedFiles = setOf(
            "ShareFileHelper.kt",
            "ShareDialogScaffold.kt",
            "StatsImageExporter.kt",
            "PlayerCardImageExporter.kt",
            "DispatchImageExporter.kt",
            "AttendanceChartsImageExporter.kt",
            "PracticeShareDialog.kt",
            "LineupShareDialog.kt",
            "UmpireShareDialog.kt"
        )
        val shareBitmapRegex = Regex("""\bShareFileHelper\.shareBitmap\b""")
        val hits = productionKotlinFiles()
            .filter { it.name !in allowedFiles }
            .filter { file ->
                file.readLines()
                    .map { it.substringBefore("//") }
                    .any { shareBitmapRegex.containsMatchIn(it) }
            }
            .map { it.name }
        assertTrue(
            "ShareFileHelper.shareBitmap called directly outside allowed share dialogs/exporters (use BitmapSharePreviewDialog instead): $hits",
            hits.isEmpty()
        )
    }

    @Test
    fun productionCode_usesCalendarDatePickerDialog() {
        val hits = productionKotlinFiles()
            .filter { it.readText().contains("android.app.DatePickerDialog") }
            .map { it.name }
        assertTrue("android.app.DatePickerDialog found (use CalendarDatePickerDialog instead): $hits", hits.isEmpty())
    }

    @Test
    fun productionCode_usesClockTimePickerDialog() {
        val hits = productionKotlinFiles()
            .filter { it.readText().contains("android.app.TimePickerDialog") }
            .map { it.name }
        assertTrue("android.app.TimePickerDialog found (use ClockTimePickerDialog instead): $hits", hits.isEmpty())
    }

    @Test
    fun productionCode_hasNoRawMaterial3DateOrTimePickers() {
        val allowedFiles = setOf(
            "CalendarDatePickerDialog.kt",
            "ClockTimePickerDialog.kt"
        )
        val rawPickerRegex = Regex("""\b(?:DatePickerDialog|TimePicker|TimeInput)\s*\(""")
        val hits = productionKotlinFiles()
            .filter { it.name !in allowedFiles }
            .filter { file ->
                file.readLines()
                    .map { it.substringBefore("//") }
                    .any { rawPickerRegex.containsMatchIn(it) }
            }
            .map { it.name }
        assertTrue(
            "Raw Material 3 DatePickerDialog/TimePicker/TimeInput used outside shared picker components: $hits",
            hits.isEmpty()
        )
    }

    @Test
    fun productionCode_usesSharedDateTimeInputFields() {
        val baselineAllowedFiles = setOf(
            "DateTimeInputFields.kt",
            "CalendarDatePickerDialog.kt",
            "YearMonthPickerDialog.kt",
            "ClockTimePickerDialog.kt",
            // 正当なボタン起動のダイアログ呼び出し箇所のみ明示許可
            "ScoreEntryDialogs.kt",
            "UmpireModePanels.kt",
            "PracticePlanEditDialogs.kt"
        )
        val pickerCallRegex = Regex("""\b(?:CalendarDatePickerDialog|YearMonthPickerDialog|ClockTimePickerDialog)\s*\(""")
        val hits = productionKotlinFiles()
            .filter { it.name !in baselineAllowedFiles }
            .filter { file ->
                file.readLines()
                    .map { it.substringBefore("//") }
                    .any { pickerCallRegex.containsMatchIn(it) }
            }
            .map { it.name }
        assertTrue(
            "Direct picker dialog call found outside allowed files (use DateInputField/YearMonthInputField/TimeInputField/DateRangeSelector): $hits",
            hits.isEmpty()
        )
    }

    @Test
    fun productionCode_nonNullAssertionDoesNotGrow() {
        // 全プロダクションコードで非null強制（!!）を禁止する（ベースライン0固定）
        val baselineByFile = emptyMap<String, Int>()
        val nonNullRegex = Regex("""!!""")
        val violations = mutableListOf<String>()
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
            val allowed = baselineByFile[file.name] ?: 0
            if (count > allowed) {
                violations.add("${file.name}: $count (baseline: $allowed)")
            }
        }
        assertTrue(
            "New non-null assertions (!!) detected above baseline: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun productionCode_hasNoNewRawModalBottomSheet() {
        // AppFormBottomSheet 実装元と既存の移行前シートをベースライン固定し、新規の素 ModalBottomSheet 使用を禁止する
        val baselineAllowedFiles = setOf(
            "DesignComponents.kt",
            "PracticePlanEditSheets.kt",
            "PlayResultBottomSheet.kt",
            "RunnerEventBottomSheet.kt",
            "ScoreEntryDialogs.kt",
            "ScoreEntryHistorySheet.kt",
            "ScoreEntrySubstitutionDialogs.kt",
            "YouthQuickPlaySheet.kt",
            "UmpireQuickMemoSheet.kt"
        )
        val rawSheetRegex = Regex("""\bModalBottomSheet\s*\(""")
        val hits = productionKotlinFiles()
            .filter { it.name !in baselineAllowedFiles }
            .filter { file ->
                file.readLines()
                    .map { it.substringBefore("//") }
                    .any { rawSheetRegex.containsMatchIn(it) }
            }
            .map { it.name }
        assertTrue(
            "Raw ModalBottomSheet() used outside baseline (use AppFormBottomSheet instead): $hits",
            hits.isEmpty()
        )
    }

    @Test
    fun productionCode_doesNotDuplicatePlayClassificationLists() {
        // PlayClassification.kt を単一ソースとし、他ファイルでのプレー結果分類セットの重複定義増加を防止する
        val duplicateSetRegex = Regex(
            """\b(?:setOf|listOf)\s*\([^)]*(?:"単打"[^)]*"二塁打"|"四球"[^)]*"死球"|"空振り三振"[^)]*"見逃し三振")""",
            setOf(RegexOption.DOT_MATCHES_ALL)
        )
        val baselineAllowedFiles = setOf(
            "PlayClassification.kt",
            // UI上の選択肢・CSVヘッダ・既存ボトムシート・既存ヘルパー（新規増加のみ禁止）
            "CsvStatsImporter.kt",
            "StatsExporter.kt",
            "PitchRecordEditHelper.kt",
            "PlayResultBottomSheet.kt",
            "PlayResultBottomSheetSections.kt",
            "ScoreEntryHelpers.kt",
            "TeamStatsDialogs.kt"
        )
        val hits = productionKotlinFiles()
            .filter { it.name !in baselineAllowedFiles }
            .filter { file ->
                val withoutLineComments = file.readLines()
                    .joinToString("\n") { it.substringBefore("//") }
                duplicateSetRegex.containsMatchIn(withoutLineComments)
            }
            .map { it.name }
        assertTrue(
            "Duplicated play classification literal list found outside PlayClassification.kt: $hits",
            hits.isEmpty()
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
        val scanTargets = listOfNotNull(
            File(main, "java"),
            File(main, "res"),
            coreDataMain?.let { File(it, "java") }
        )
            .filter { it.exists() }
            .flatMap { dir ->
                dir.walkTopDown()
                    .filter { it.isFile && it.extension in setOf("kt", "java", "xml") }
                    .toList()
            }

        val secretHits = scanTargets
            .filter { secretRegex.containsMatchIn(it.readText()) }
            .map { file ->
                val base = if (file.toPath().startsWith(main.toPath())) main else coreDataMain ?: main
                file.relativeTo(base).path.replace('\\', '/')
            }
        assertTrue("Hardcoded secret pattern found: $secretHits", secretHits.isEmpty())

        val handleHits = scanTargets
            .filter { it.readText().contains(legacyHandle, ignoreCase = true) }
            .map { file ->
                val base = if (file.toPath().startsWith(main.toPath())) main else coreDataMain ?: main
                file.relativeTo(base).path.replace('\\', '/')
            }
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

    /** `name(` の呼び出し全体（対応する閉じ括弧まで）を抽出する。 */
    private fun callBlocks(src: String, name: String): List<Pair<Int, String>> {
        val result = mutableListOf<Pair<Int, String>>()
        Regex("""\b${Regex.escape(name)}\(""").findAll(src).forEach { m ->
            var depth = 1
            var i = m.range.last + 1
            while (depth > 0 && i < src.length) {
                when (src[i]) {
                    '(' -> depth++
                    ')' -> depth--
                }
                i++
            }
            result.add(src.substring(0, m.range.first).count { it == '\n' } + 1 to src.substring(m.range.first, i))
        }
        return result
    }

    private fun alertDialogViolations(allowedFile: String, keywords: List<String>, titleOnly: Boolean): List<String> =
        productionKotlinFiles()
            .filter { it.name != allowedFile }
            .flatMap { file ->
                callBlocks(file.readText(), "AlertDialog").mapNotNull { (line, block) ->
                    val target = if (titleOnly) {
                        Regex("""title\s*=\s*\{[^\n]*""").find(block)?.value.orEmpty()
                    } else {
                        block
                    }
                    if (keywords.any { target.contains(it) }) "${file.name}:$line" else null
                }
            }

    @Test
    fun productionCode_usesUnsavedChangesDialog() {
        val baselineAllowedFiles = setOf(
            // 審判モードの「全リセット確認」は未保存変更の破棄ではなく履歴保存の選択ダイアログ
            "UmpireModeDialogs.kt"
        )
        val hits = alertDialogViolations("UnsavedChangesDialog.kt", listOf("破棄", "未保存", "保存せず"), titleOnly = false)
            .filter { hit -> baselineAllowedFiles.none { hit.startsWith(it) } }
        assertTrue("Use UnsavedChangesDialog instead of custom AlertDialog: $hits", hits.isEmpty())
    }

    @Test
    fun productionCode_usesDeleteConfirmDialog() {
        val hits = alertDialogViolations("DeleteConfirmDialog.kt", listOf("削除"), titleOnly = true)
        assertTrue("Use DeleteConfirmDialog instead of custom AlertDialog: $hits", hits.isEmpty())
    }

    @Test
    fun productionCode_outlinedTextFieldUsesUnifiedShape() {
        val baselineAllowedFiles = setOf(
            // 検索バー等、意図的に丸型（24.dp）にしている画面
            "DrillNoteListScreen.kt"
        )
        val okShape = Regex("""\bshape\s*=\s*(AppInputFieldShape|RoundedCornerShape\(12\.dp\))""")
        val hits = productionKotlinFiles()
            .filter { it.name !in baselineAllowedFiles }
            .flatMap { file ->
                callBlocks(file.readText(), "OutlinedTextField").mapNotNull { (line, block) ->
                    if (okShape.containsMatchIn(block)) null else "${file.name}:$line"
                }
            }
        assertTrue("OutlinedTextField must use AppInputFieldShape: $hits", hits.isEmpty())
    }

    @Test
    fun productionCode_usesNumberStepperRow() {
        val stepperText = Regex("""\bText\(\s*"[-−＋+]"""")
        val hits = productionKotlinFiles()
            .filter { it.name != "NumberStepperRow.kt" }
            .filter { stepperText.containsMatchIn(it.readText()) }
            .map { it.name }
        assertTrue("Use NumberStepperRow instead of custom -/+ steppers: $hits", hits.isEmpty())
    }

    @Test
    fun uiCode_doesNotBlockSheetHiddenOrDisableBack() {
        val dismissOnSwipeFalseRegex = Regex("""\bdismissOnSwipe\s*=\s*false\b""")
        val confirmValueChangeHiddenRegex = Regex(
            """\bconfirmValueChange\s*=\s*\{[^}]*SheetValue\.Hidden""",
            setOf(RegexOption.DOT_MATCHES_ALL)
        )
        val uiFiles = productionKotlinFiles()
            .filter { it.path.replace('\\', '/').contains("/ui/") }
        val violations = mutableListOf<String>()
        uiFiles.forEach { file ->
            val withoutLineComments = file.readLines()
                .joinToString("\n") { it.substringBefore("//") }
            if (dismissOnSwipeFalseRegex.containsMatchIn(withoutLineComments)) {
                violations.add("${file.name}: dismissOnSwipe = false")
            }
            if (confirmValueChangeHiddenRegex.containsMatchIn(withoutLineComments)) {
                violations.add("${file.name}: confirmValueChange references SheetValue.Hidden")
            }
        }
        assertTrue(
            "Bottom sheet must not block SheetValue.Hidden or disable back via dismissOnSwipe = false: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun editAndEntryScreens_doNotInstantiateTeamStatsViewModel() {
        val vmCallRegex = Regex("""\bTeamStatsViewModel\s*\(""")
        val hits = productionKotlinFiles()
            .filter { it.name.endsWith("EditScreen.kt") || it.name.endsWith("EntryScreen.kt") }
            .filter { file ->
                file.readLines()
                    .map { it.substringBefore("//") }
                    .any { vmCallRegex.containsMatchIn(it) }
            }
            .map { it.name }
        assertTrue(
            "*EditScreen.kt / *EntryScreen.kt must not instantiate TeamStatsViewModel directly (use lightweight loader): $hits",
            hits.isEmpty()
        )
    }

    @Test
    fun productionCode_allPersistentStoresAreRegisteredInBackup() {
        val rawCoordinator = text("java/com/example/baseballscoresheet/data/BackupCoordinator.kt")
        val blockCommentRegex = Regex("""/\*.*?\*/""", setOf(RegexOption.DOT_MATCHES_ALL))
        val backupCoordinatorSrc = rawCoordinator
            .replace(blockCommentRegex, "")
            .lines()
            .joinToString("\n") { it.substringBefore("//") }

        val topLevelTypeRegex = Regex("""^(?:internal\s+|private\s+|public\s+)?(?:class|object)\s+([A-Za-z_][A-Za-z0-9_]*)""", RegexOption.MULTILINE)
        val jsonStoreAllowlist = setOf("JsonFileStore.kt", "DataRepository.kt")

        // (a) JsonFileStore を使用する全プロダクションファイルのクラス名が BackupCoordinator.kt コード本体で参照されていること
        val missingJsonStores = productionKotlinFiles()
            .filter { it.name !in jsonStoreAllowlist }
            .filter { file ->
                val stripped = file.readText().replace(blockCommentRegex, "")
                    .lines().joinToString("\n") { it.substringBefore("//") }
                stripped.contains("JsonFileStore")
            }
            .filter { file ->
                val fileType = file.name.removeSuffix(".kt")
                val topLevelTypes = topLevelTypeRegex.findAll(file.readText()).map { it.groupValues[1] }.toList()
                val candidates = (listOf(fileType) + topLevelTypes.filter { it == fileType }).distinct()
                candidates.none { className ->
                    Regex("""\b${Regex.escape(className)}\b""").containsMatchIn(backupCoordinatorSrc)
                }
            }
            .map { it.name }
        assertTrue(
            "Store using JsonFileStore is not registered in BackupCoordinator.kt: $missingJsonStores",
            missingJsonStores.isEmpty()
        )

        // (b) 端末ローカル専用許可リスト以外の SharedPreferences 利用ファイルのトップレベル型名が BackupCoordinator.kt コード本体に含まれること
        val deviceLocalPrefsAllowlist = setOf(
            "AppUpdateChecker.kt",
            "DataRepository.kt",
            "PracticeUtils.kt",
            "PitcherConditionAnalyzer.kt",
            "ScoreTrainingModels.kt"
        )
        val prefsApiRegex = Regex("""\b(?:getSharedPreferences|getPreferences|getDefaultSharedPreferences)\s*\(""")
        val missingPrefsStores = productionKotlinFiles()
            .filter { it.name !in deviceLocalPrefsAllowlist }
            .filter { file ->
                val stripped = file.readText().replace(blockCommentRegex, "")
                    .lines().joinToString("\n") { it.substringBefore("//") }
                prefsApiRegex.containsMatchIn(stripped)
            }
            .filter { file ->
                val fileType = file.name.removeSuffix(".kt")
                val topLevelTypes = topLevelTypeRegex.findAll(file.readText()).map { it.groupValues[1] }.toList()
                val candidates = (listOf(fileType) + topLevelTypes.filter { it == fileType }).distinct()
                candidates.none { typeName ->
                    Regex("""\b${Regex.escape(typeName)}\b""").containsMatchIn(backupCoordinatorSrc)
                }
            }
            .map { it.name }
        assertTrue(
            "SharedPreferences store is not registered in BackupCoordinator.kt (or add to deviceLocalPrefsAllowlist if device-local only): $missingPrefsStores",
            missingPrefsStores.isEmpty()
        )
    }

    @Test
    fun productionCode_listCardsUseIconButtonInsteadOfTextEditOrDelete() {
        val allowedDialogFiles = setOf(
            "DeleteConfirmDialog.kt",
            "UnsavedChangesDialog.kt"
        )
        val textButtonEditDeleteRegex = Regex(
            """\bTextButton\s*\([^)]*\)\s*\{\s*Text\(\s*"(編集|削除)"""",
            setOf(RegexOption.DOT_MATCHES_ALL)
        )
        val hits = productionKotlinFiles()
            .filter { it.name !in allowedDialogFiles }
            .filter { file ->
                val withoutComments = file.readLines()
                    .joinToString("\n") { it.substringBefore("//") }
                textButtonEditDeleteRegex.containsMatchIn(withoutComments)
            }
            .map { it.name }
        assertTrue(
            "Use IconButton(Icons.Outlined.Edit / Delete) instead of TextButton(\"編集\"/\"削除\") in list cards: $hits",
            hits.isEmpty()
        )
    }

    @Test
    fun appEditScreenScaffoldFiles_mustUseUnsavedChangesDialog() {
        val scaffoldCallRegex = Regex("""\bAppEditScreenScaffold\s*\(""")
        val hits = productionKotlinFiles()
            .filter { it.name != "AppEditScreenScaffold.kt" }
            .filter { file ->
                val withoutComments = file.readLines()
                    .joinToString("\n") { it.substringBefore("//") }
                scaffoldCallRegex.containsMatchIn(withoutComments) &&
                    !withoutComments.contains("UnsavedChangesDialog")
            }
            .map { it.name }
        assertTrue(
            "Files using AppEditScreenScaffold must guard unsaved edits with UnsavedChangesDialog: $hits",
            hits.isEmpty()
        )
    }

    @Test
    fun uiCode_pointerInputKeysDoNotIncludeCallbackLambdas() {
        val pointerInputRegex = Regex("""\.pointerInput\s*\(([^)]*)\)""")
        val forbiddenKeyRegex = Regex("""\b(onMoveItem|moveTeamToIndex|onReorder\w*|onApply\w*|onSelect\w*)\b""")
        val hits = mutableListOf<String>()
        productionKotlinFiles()
            .filter { it.path.replace('\\', '/').contains("/ui/") }
            .forEach { file ->
                val withoutComments = file.readLines()
                    .joinToString("\n") { it.substringBefore("//") }
                pointerInputRegex.findAll(withoutComments).forEach { match ->
                    val keys = match.groupValues[1]
                    if (forbiddenKeyRegex.containsMatchIn(keys)) {
                        hits.add("${file.name}: pointerInput($keys)")
                    }
                }
            }
        assertTrue(
            "pointerInput keys must not contain callback lambdas (use rememberUpdatedState instead): $hits",
            hits.isEmpty()
        )
    }

    @Test
    fun uiCode_usesOutlinedArrowBackInsteadOfFilled() {
        val hits = productionKotlinFiles()
            .filter { file ->
                file.readLines()
                    .map { it.substringBefore("//") }
                    .any { it.contains("Icons.AutoMirrored.Filled.ArrowBack") }
            }
            .map { it.name }
        assertTrue(
            "Use Icons.AutoMirrored.Outlined.ArrowBack instead of Filled: $hits",
            hits.isEmpty()
        )
    }

    @Test
    fun uiCode_textButtonDoesNotOverridePrimaryTextColor() {
        val textButtonBlockRegex = Regex("""TextButton\s*\([^)]*\)\s*\{[^}]*Text\([^)]*color\s*=\s*MaterialTheme\.colorScheme\.primary[^)]*\)""")
        val hits = productionKotlinFiles()
            .filter { file -> textButtonBlockRegex.containsMatchIn(file.readText()) }
            .map { it.name }
        assertTrue(
            "Do not force color = MaterialTheme.colorScheme.primary inside TextButton Text (breaks disabled state): $hits",
            hits.isEmpty()
        )
    }

    @Test
    fun uiCode_unifiesDuplicateAndCopyWording() {
        val forbiddenPhrases = listOf(
            "\"コピーして新規作成\"",
            "\"コピーを作成\"",
            "\"このプランをコピーして新規作成\"",
            "\"テキストコピー\""
        )
        val hits = mutableListOf<String>()
        productionKotlinFiles().forEach { file ->
            file.readLines().forEachIndexed { idx, line ->
                val code = line.substringBefore("//")
                forbiddenPhrases.forEach { phrase ->
                    if (code.contains(phrase)) {
                        hits.add("${file.name}:${idx + 1}: $phrase")
                    }
                }
            }
        }
        assertTrue(
            "Use unified wording (複製 / テキストをコピー): $hits",
            hits.isEmpty()
        )
    }

    @Test
    fun proguardRules_protectsR8FullModeForSerializationMediaPipeAndNav3() {
        val buildGradle = File("build.gradle.kts").readText()
        assertTrue(
            "release buildType must keep isMinifyEnabled = true",
            buildGradle.contains("isMinifyEnabled = true")
        )
        assertTrue(
            "release buildType must include proguard-rules.pro",
            buildGradle.contains("\"proguard-rules.pro\"")
        )

        val rules = File("proguard-rules.pro").readText()
        val requiredSnippets = listOf(
            "Signature",
            "EnclosingMethod",
            "*Annotation*",
            "InnerClasses",
            "kotlinx.serialization.KSerializer serializer(...)",
            "@kotlinx.serialization.Serializable",
            "\$\$serializer",
            "Companion;",
            "implements androidx.navigation3.runtime.NavKey",
            "-keepclassmembers enum com.example.baseballscoresheet.**",
            "-keep interface com.google.firebase.components.ComponentRegistrar",
            "implements com.google.firebase.components.ComponentRegistrar",
            "com.google.mediapipe.**"
        )
        val missing = requiredSnippets.filterNot { rules.contains(it) }
        assertTrue(
            "app/proguard-rules.pro is missing required R8 full-mode keep rules: $missing",
            missing.isEmpty()
        )
    }

    @Test
    fun serializableClasses_areAllCoveredByProguardPackageAndNavKeysAreSerializable() {
        val uncoveredPackages = productionKotlinFiles()
            .filter { file ->
                val withoutComments = file.readLines()
                    .joinToString("\n") { it.substringBefore("//") }
                withoutComments.contains("@Serializable")
            }
            .filter { file ->
                val pkgLine = file.readLines().firstOrNull { it.trimStart().startsWith("package ") }.orEmpty()
                !pkgLine.contains("com.example.baseballscoresheet")
            }
            .map { it.name }
        assertTrue(
            "@Serializable classes outside com.example.baseballscoresheet are not covered by proguard-rules.pro: $uncoveredPackages",
            uncoveredPackages.isEmpty()
        )

        val navKeysFile = File(main, "java/com/example/baseballscoresheet/NavigationKeys.kt")
        if (navKeysFile.isFile) {
            val lines = navKeysFile.readLines()
            val navKeyRegex = Regex("""\bdata\s+(?:class|object)\s+([A-Za-z_][A-Za-z0-9_]*)\b[^:]*:\s*NavKey""")
            val missingAnnotation = mutableListOf<String>()
            lines.forEachIndexed { idx, line ->
                val match = navKeyRegex.find(line)
                if (match != null) {
                    val prevWindow = lines.subList((idx - 3).coerceAtLeast(0), idx + 1).joinToString("\n")
                    if (!prevWindow.contains("@Serializable")) {
                        missingAnnotation.add(match.groupValues[1])
                    }
                }
            }
            assertTrue(
                "NavKey declarations must be annotated @Serializable: $missingAnnotation",
                missingAnnotation.isEmpty()
            )
        }
    }

    @Test
    fun uiCode_usesAppFullScreenDialogInsteadOfRawFullScreenDialog() {
        val rawFullScreenRegex = Regex("""\busePlatformDefaultWidth\s*=\s*false\b""")
        val hits = productionKotlinFiles()
            .filter { it.name != "AppFullScreenDialog.kt" }
            .filter { file ->
                file.readLines()
                    .map { it.substringBefore("//") }
                    .any { rawFullScreenRegex.containsMatchIn(it) }
            }
            .map { it.name }
        assertTrue(
            "Use AppFullScreenDialog instead of raw Dialog(usePlatformDefaultWidth = false) so AppToast stays visible: $hits",
            hits.isEmpty()
        )
    }

    @Test
    fun uiCode_scoreAndPositionScreensSyncSeasonPlayer() {
        val guardedFiles = setOf(
            "ScoreEntrySubstitutionDelegate.kt",
            "ScoreModeScreen.kt",
            "PositionEditScreen.kt"
        )
        val rawInsertRegex = Regex("""\brepository\.insertPlayer\s*\(""")
        val hits = productionKotlinFiles()
            .filter { it.name in guardedFiles }
            .filter { file ->
                file.readLines()
                    .map { it.substringBefore("//") }
                    .any { rawInsertRegex.containsMatchIn(it) }
            }
            .map { it.name }
        assertTrue(
            "Use repository.insertPlayerWithCurrentSeason(...) so SeasonPlayer stays synced: $hits",
            hits.isEmpty()
        )
    }
}
