package com.example.baseballscoresheet.ui.stats

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.outlined.CalendarToday
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import com.example.baseballscoresheet.ui.icons.outlined.Download
import com.example.baseballscoresheet.ui.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.CsvImportMode
import com.example.baseballscoresheet.data.CsvParseResult
import com.example.baseballscoresheet.data.CsvStatsImporter
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.CalendarDatePickerDialog
import com.example.baseballscoresheet.ui.components.DivisionSingleSelectRow
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.OpponentTeamField
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.ui.components.UnsavedChangesDialog
import com.example.baseballscoresheet.ui.components.SectionLabel
import com.example.baseballscoresheet.ui.components.TournamentNameField
import com.example.baseballscoresheet.util.InputSizeLimitExceededException
import com.example.baseballscoresheet.util.SecurityUtils
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

private const val MAX_CSV_IMPORT_BYTES = 5L * 1024L * 1024L

@Composable
fun StatsImportScreen(
    repository: DataRepository,
    onImported: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel = remember(repository) { TeamStatsViewModel(repository, scope) }
    val uiState by viewModel.uiState.collectAsState()

    var mode by remember { mutableStateOf(CsvImportMode.GAME_RESULTS) }
    var rawText by remember { mutableStateOf("") }
    var fileLoadError by remember { mutableStateOf<String?>(null) }

    val currentFiscalYear = remember { SeasonLogic.currentFiscalYear() }
    val availableFiscalYears = remember(uiState.myTeamSeasons, currentFiscalYear) {
        (uiState.myTeamSeasons.mapNotNull { it.fiscalYear } +
            listOf(currentFiscalYear, currentFiscalYear - 1, currentFiscalYear - 2))
            .distinct()
            .sortedDescending()
    }
    var selectedFiscalYear by remember(currentFiscalYear) { mutableStateOf(currentFiscalYear) }
    var selectedDivisionId by remember { mutableStateOf<Long?>(null) }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    rawText = SecurityUtils.readTextAutoCharsetWithLimit(stream, MAX_CSV_IMPORT_BYTES)
                    fileLoadError = null
                }
            } catch (_: InputSizeLimitExceededException) {
                fileLoadError = "ファイルサイズが大きすぎます（上限 5MB）"
            } catch (_: Exception) {
                fileLoadError = "ファイルの読み込みに失敗しました"
            }
        }
    }

    val saveTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val sample = CsvStatsImporter.formatGuide(mode).sampleCsv
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    // Excel文字化け防止のためUTF-8 BOM付きで出力
                    out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                    out.write(sample.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "テンプレートCSVを保存しました", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(context, "テンプレート保存に失敗しました", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val parseResult = remember(
        rawText,
        mode,
        uiState.myPlayers,
        uiState.myTeamSeasons,
        uiState.seasonPlayers,
        selectedFiscalYear
    ) {
        if (rawText.isBlank()) null else viewModel.parseCsv(rawText, mode, selectedFiscalYear)
    }

    var isImporting by remember { mutableStateOf(false) }
    var duplicatePolicy by remember { mutableStateOf(CsvDuplicateMergePolicy.SKIP_EXISTING) }

    StatsImportContent(
        mode = mode,
        rawText = rawText,
        fileLoadError = fileLoadError,
        parseResult = parseResult,
        availableFiscalYears = availableFiscalYears,
        currentFiscalYear = currentFiscalYear,
        selectedFiscalYear = selectedFiscalYear,
        myTeamSeasons = uiState.myTeamSeasons,
        myTeamDivisions = uiState.myTeamDivisions,
        selectedDivisionId = selectedDivisionId,
        opponentTeams = uiState.opponentTeams,
        availableTournaments = uiState.availableTournaments,
        isImporting = isImporting,
        duplicatePolicy = duplicatePolicy,
        onDuplicatePolicyChange = { duplicatePolicy = it },
        onModeChange = { mode = it },
        onFiscalYearChange = { selectedFiscalYear = it },
        onDivisionChange = { selectedDivisionId = it },
        onRawTextChange = { rawText = it },
        onPickFile = { fileLauncher.launch(arrayOf("text/*", "text/csv", "application/octet-stream")) },
        onCopyTemplate = {
            val sample = CsvStatsImporter.formatGuide(mode).sampleCsv
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("template_csv", sample))
            Toast.makeText(context, "テンプレートCSVをコピーしました", Toast.LENGTH_SHORT).show()
        },
        onSaveTemplate = {
            val fileName = CsvStatsImporter.formatGuide(mode).templateFileName
            saveTemplateLauncher.launch(fileName)
        },
        onPasteSample = {
            rawText = CsvStatsImporter.formatGuide(mode).sampleCsv
            fileLoadError = null
        },
        onImport = { fallbackDate, fallbackOpponent, fallbackTournament, divisionId, result ->
            if (isImporting) return@StatsImportContent
            val needsFallbackDate = when (result.mode) {
                CsvImportMode.GAME_RESULTS -> false
                CsvImportMode.BATTING -> result.batterRows.any {
                    it.matchedPlayer != null && it.errorReason == null && it.date.isBlank()
                }
                CsvImportMode.PITCHING -> result.pitcherRows.any {
                    it.matchedPlayer != null && it.errorReason == null && it.date.isBlank()
                }
            }
            val normalizedFallbackDate = SeasonLogic.normalizeDateOrNull(fallbackDate)
            if (needsFallbackDate && normalizedFallbackDate == null) {
                Toast.makeText(context, "共通の試合日は YYYY-MM-DD 形式で正しい日付を入力してください", Toast.LENGTH_SHORT).show()
                return@StatsImportContent
            }
            isImporting = true
            scope.launch {
                try {
                    val count = viewModel.saveImportedCsvGames(
                        fallbackDate = normalizedFallbackDate ?: fallbackDate,
                        fallbackOpponentName = fallbackOpponent,
                        fallbackTournamentName = fallbackTournament,
                        parseResult = result,
                        fallbackDivisionId = divisionId,
                        duplicatePolicy = duplicatePolicy
                    )
                    if (count > 0) {
                        val policyNote = if (mode != CsvImportMode.GAME_RESULTS) {
                            "（重複選手: ${duplicatePolicy.label}）"
                        } else ""
                        Toast.makeText(context, "${count}試合分のデータを取り込みました$policyNote", Toast.LENGTH_SHORT).show()
                        onImported()
                    }
                } finally {
                    isImporting = false
                }
            }
        },
        onBack = onBack,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StatsImportContent(
    mode: CsvImportMode,
    rawText: String,
    fileLoadError: String?,
    parseResult: CsvParseResult?,
    availableFiscalYears: List<Int>,
    currentFiscalYear: Int,
    selectedFiscalYear: Int,
    myTeamSeasons: List<TeamSeason> = emptyList(),
    myTeamDivisions: List<TeamDivision>,
    selectedDivisionId: Long?,
    opponentTeams: List<Team> = emptyList(),
    availableTournaments: List<String> = emptyList(),
    isImporting: Boolean = false,
    duplicatePolicy: CsvDuplicateMergePolicy = CsvDuplicateMergePolicy.SKIP_EXISTING,
    onDuplicatePolicyChange: (CsvDuplicateMergePolicy) -> Unit = {},
    onModeChange: (CsvImportMode) -> Unit,
    onFiscalYearChange: (Int) -> Unit,
    onDivisionChange: (Long?) -> Unit,
    onRawTextChange: (String) -> Unit,
    onPickFile: () -> Unit,
    onCopyTemplate: () -> Unit,
    onSaveTemplate: () -> Unit,
    onPasteSample: () -> Unit,
    onImport: (
        fallbackDate: String,
        fallbackOpponent: String,
        fallbackTournament: String,
        fallbackDivisionId: Long?,
        result: CsvParseResult
    ) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val todayStr = remember {
        val cal = Calendar.getInstance()
        String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    val selectedSeason = remember(myTeamSeasons, selectedFiscalYear) {
        myTeamSeasons.firstOrNull { it.fiscalYear == selectedFiscalYear }
    }
    var fallbackDate by remember {
        mutableStateOf(
            CsvStatsImporter.defaultDateForFiscalYear(
                fiscalYear = selectedFiscalYear,
                currentFiscalYear = currentFiscalYear,
                todayDate = todayStr,
                season = selectedSeason
            )
        )
    }
    var fallbackDateError by remember { mutableStateOf<String?>(null) }
    var fallbackOpponent by remember { mutableStateOf("") }
    var fallbackTournament by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val hasUnsavedImport = rawText.isNotBlank()
    val handleBack: () -> Unit = {
        if (hasUnsavedImport) showDiscardDialog = true else onBack()
    }
    BackHandler(enabled = hasUnsavedImport) {
        showDiscardDialog = true
    }

    val guide = remember(mode) { CsvStatsImporter.formatGuide(mode) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "CSV / TSV インポート",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "戻る"
                        )
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        ResponsiveContentContainer(
            maxWidth = ResponsiveMaxWidth.Form,
            modifier = Modifier.padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
            // 1. 取り込み種別
            SectionLabel(title = "1. 取り込むデータの種類を選択")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                CsvImportMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { onModeChange(m) },
                        label = { Text(m.label) }
                    )
                }
            }

            // フォーマットガイド＆テンプレート出力
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Text(
                        text = guide.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = "必須の列",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        guide.requiredColumns.forEach { col ->
                            NeutralTag(text = col, accent = true)
                        }
                    }

                    Text(
                        text = "任意の列（あると自動反映）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        guide.optionalColumns.forEach { col ->
                            NeutralTag(text = col)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        OutlinedButton(
                            onClick = onCopyTemplate,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(AppSpacing.xs))
                            Text("テンプレコピー", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onSaveTemplate,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(AppSpacing.xs))
                            Text("CSV保存", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    TextButton(
                        onClick = onPasteSample,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("入力欄にサンプルを入れて試す")
                    }
                }
            }

            // 2. 対象年度・部門
            SectionLabel(
                title = if (myTeamDivisions.isNotEmpty()) {
                    "2. 対象年度・部門を選択"
                } else {
                    "2. 対象年度を選択"
                }
            )
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Text(
                        text = "年度",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        availableFiscalYears.forEach { year ->
                            FilterChip(
                                selected = selectedFiscalYear == year,
                                onClick = {
                                    onFiscalYearChange(year)
                                    val nextSeason = myTeamSeasons.firstOrNull { it.fiscalYear == year }
                                    fallbackDate = CsvStatsImporter.defaultDateForFiscalYear(
                                        fiscalYear = year,
                                        currentFiscalYear = currentFiscalYear,
                                        todayDate = todayStr,
                                        season = nextSeason
                                    )
                                    fallbackDateError = null
                                },
                                label = { Text("${year}年度") }
                            )
                        }
                    }
                    Text(
                        text = "日付列がないCSVの基準日と、個人成績の背番号照合に使用されます。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (myTeamDivisions.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "部門",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        DivisionSingleSelectRow(
                            divisions = myTeamDivisions,
                            selectedDivisionId = selectedDivisionId,
                            onSelect = onDivisionChange
                        )
                        Text(
                            text = "CSVに「部門」列がない行・空欄の行にこの部門が設定されます。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 3. データ入力
            SectionLabel(title = "3. CSV / TSV を読み込み")
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    OutlinedButton(
                        onClick = onPickFile,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null)
                        Spacer(Modifier.width(AppSpacing.xs))
                        Text("CSV / TSV ファイルを選択する")
                    }

                    if (fileLoadError != null) {
                        Text(
                            text = fileLoadError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    OutlinedTextField(
                        value = rawText,
                        onValueChange = onRawTextChange,
                        label = { Text("または CSV / TSV テキストを貼り付け") },
                        placeholder = { Text(guide.sampleCsv.lines().first()) },
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 個人成績モードでCSV内に日付・相手列がない場合のみ使う共通試合情報
            if (mode != CsvImportMode.GAME_RESULTS &&
                (parseResult == null || !parseResult.hasDateColumn || !parseResult.hasOpponentColumn)
            ) {
                SectionLabel(title = "共通の試合情報（CSVに日付・対戦相手列が無い場合のみ使用）")
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        OutlinedTextField(
                            value = fallbackDate,
                            onValueChange = {
                                fallbackDate = it
                                fallbackDateError = if (it.isNotBlank() && SeasonLogic.normalizeDateOrNull(it) == null) {
                                    "YYYY-MM-DD 形式で正しい日付を入力してください"
                                } else {
                                    null
                                }
                            },
                            label = { Text("試合日 (YYYY-MM-DD)") },
                            isError = fallbackDateError != null,
                            supportingText = fallbackDateError?.let { err -> { Text(err) } },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(onClick = { showDatePicker = true }) {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarToday,
                                        contentDescription = "カレンダーから選択"
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OpponentTeamField(
                            value = fallbackOpponent,
                            teams = opponentTeams,
                            onValueChange = { fallbackOpponent = it },
                            onSelectTeam = { team -> fallbackOpponent = team.name },
                            label = "対戦相手名（例: 東小ベアーズ）",
                            placeholder = "入力または登録済みチームを選択"
                        )
                        TournamentNameField(
                            value = fallbackTournament,
                            onValueChange = { fallbackTournament = it },
                            suggestions = availableTournaments,
                            label = "大会名（任意）",
                            placeholder = "例: 春季大会、練習試合"
                        )
                    }
                }
            }

            // 4. 解析プレビュー
            if (parseResult != null) {
                val gameCount = parseResult.distinctGameCount(
                    fallbackDate = fallbackDate,
                    fallbackOpponent = fallbackOpponent.ifBlank { "対戦相手" }
                )
                SectionLabel(
                    title = "4. 解析プレビュー（有効 ${parseResult.matchedCount} / ${parseResult.totalCount} 件 ・ ${gameCount}試合）"
                )
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        if (parseResult.recognizedColumns.isNotEmpty()) {
                            Text(
                                text = "認識した列: ${parseResult.recognizedColumns.joinToString(" / ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        parseResult.warnings.forEach { w ->
                            Text(
                                text = w,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        when (parseResult.mode) {
                            CsvImportMode.GAME_RESULTS -> {
                                parseResult.gameResultRows.take(20).forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            val tPrefix = if (row.tournamentName.isNotBlank()) "[${row.tournamentName}] " else ""
                                            Text(
                                                text = "${row.date} ${tPrefix}vs ${row.opponentName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val resolvedDivId = CsvStatsImporter.resolveDivisionId(
                                                rawDivisionName = row.divisionName,
                                                divisions = myTeamDivisions,
                                                fallbackDivisionId = selectedDivisionId
                                            )
                                            val divLabel = SeasonLogic.resolveDivisionName(
                                                divisionId = resolvedDivId,
                                                divisions = myTeamDivisions,
                                                useShortName = true
                                            )
                                            val metaParts = buildList {
                                                if (!divLabel.isNullOrBlank()) add(divLabel)
                                                add(if (row.isHome) "ホーム" else "アウェイ")
                                                if (row.location.isNotBlank()) add(row.location)
                                            }
                                            Text(
                                                text = metaParts.joinToString(" / "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (row.errorReason != null) {
                                                Text(
                                                    text = "${row.rowIndex}行目: ${row.errorReason}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                        NeutralTag(
                                            text = if (row.isValid) "${row.myTeamScore} - ${row.opponentScore}" else "エラー",
                                            accent = row.isValid
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }

                            CsvImportMode.BATTING -> {
                                parseResult.batterRows.take(20).forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${row.rawLabel} → ${row.matchedPlayer?.nameWithUniform ?: "未一致"}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            val resolvedDivId = CsvStatsImporter.resolveDivisionId(
                                                rawDivisionName = row.divisionName,
                                                divisions = myTeamDivisions,
                                                fallbackDivisionId = selectedDivisionId
                                            )
                                            val divLabel = SeasonLogic.resolveDivisionName(
                                                divisionId = resolvedDivId,
                                                divisions = myTeamDivisions,
                                                useShortName = true
                                            )
                                            val subText = buildList {
                                                if (!divLabel.isNullOrBlank()) add(divLabel)
                                                val matchText = "${row.date} vs ${row.opponentName}".trim()
                                                if (row.date.isNotBlank() || row.opponentName.isNotBlank()) add(matchText)
                                            }.joinToString(" / ")
                                            if (subText.isNotBlank()) {
                                                Text(
                                                    text = subText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            row.errorReason?.let { err ->
                                                Text(
                                                    text = "エラー: $err（インポート対象外）",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                        NeutralTag(
                                            text = if (row.errorReason != null) "対象外" else "${row.line.pa}打席 ${row.line.hits}安打",
                                            accent = row.matchedPlayer != null && row.errorReason == null
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }

                            CsvImportMode.PITCHING -> {
                                parseResult.pitcherRows.take(20).forEach { row ->
                                    val ip = "${row.line.outsRecorded / 3}.${row.line.outsRecorded % 3}"
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${row.rawLabel} → ${row.matchedPlayer?.nameWithUniform ?: "未一致"}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            val resolvedDivId = CsvStatsImporter.resolveDivisionId(
                                                rawDivisionName = row.divisionName,
                                                divisions = myTeamDivisions,
                                                fallbackDivisionId = selectedDivisionId
                                            )
                                            val divLabel = SeasonLogic.resolveDivisionName(
                                                divisionId = resolvedDivId,
                                                divisions = myTeamDivisions,
                                                useShortName = true
                                            )
                                            val subText = buildList {
                                                if (!divLabel.isNullOrBlank()) add(divLabel)
                                                val matchText = "${row.date} vs ${row.opponentName}".trim()
                                                if (row.date.isNotBlank() || row.opponentName.isNotBlank()) add(matchText)
                                            }.joinToString(" / ")
                                            if (subText.isNotBlank()) {
                                                Text(
                                                    text = subText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            row.errorReason?.let { err ->
                                                Text(
                                                    text = "エラー: $err（インポート対象外）",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                        NeutralTag(
                                            text = if (row.errorReason != null) "対象外" else "${ip}回 ${row.line.strikeouts}K",
                                            accent = row.matchedPlayer != null && row.errorReason == null
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
            }

            if (mode != CsvImportMode.GAME_RESULTS) {
                Text(
                    text = "同一試合に既存選手がいる場合の処理（既定は既存を維持して上書きを防止）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    CsvDuplicateMergePolicy.entries.forEach { policy ->
                        FilterChip(
                            selected = duplicatePolicy == policy,
                            onClick = { onDuplicatePolicyChange(policy) },
                            label = { Text(policy.label) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Button(
                onClick = {
                    if (parseResult != null) {
                        onImport(
                            fallbackDate,
                            fallbackOpponent,
                            fallbackTournament,
                            selectedDivisionId,
                            parseResult
                        )
                    }
                },
                enabled = !isImporting && (parseResult?.matchedCount ?: 0) > 0,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("有効な ${parseResult?.matchedCount ?: 0} 件を取り込む")
            }
            }
        }
    }

    if (showDatePicker) {
        CalendarDatePickerDialog(
            initialDate = fallbackDate,
            onDateSelected = {
                fallbackDate = it
                fallbackDateError = null
            },
            onDismiss = { showDatePicker = false }
        )
    }

    if (showDiscardDialog) {
        UnsavedChangesDialog(
            onDiscard = {
                showDiscardDialog = false
                onBack()
            },
            onDismiss = { showDiscardDialog = false },
            title = "取り込みを中断しますか？",
            message = "読み込み済みのCSVデータは取り込まれずに破棄されます。"
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun StatsImportPreview() {
    BaseballScoreSheetTheme {
        StatsImportContent(
            mode = CsvImportMode.GAME_RESULTS,
            rawText = "",
            fileLoadError = null,
            parseResult = null,
            availableFiscalYears = listOf(2026, 2025, 2024),
            currentFiscalYear = 2026,
            selectedFiscalYear = 2026,
            myTeamDivisions = listOf(
                TeamDivision(1L, 1L, "Aチーム", "A"),
                TeamDivision(2L, 1L, "Bチーム", "B")
            ),
            selectedDivisionId = 1L,
            onModeChange = {},
            onFiscalYearChange = {},
            onDivisionChange = {},
            onRawTextChange = {},
            onPickFile = {},
            onCopyTemplate = {},
            onSaveTemplate = {},
            onPasteSample = {},
            onImport = { _, _, _, _, _ -> },
            onBack = {}
        )
    }
}
