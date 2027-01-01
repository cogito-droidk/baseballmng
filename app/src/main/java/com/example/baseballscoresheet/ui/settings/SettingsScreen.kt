package com.example.baseballscoresheet.ui.settings

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.safeLaunch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import com.example.baseballscoresheet.ui.icons.outlined.CloudUpload
import com.example.baseballscoresheet.ui.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Delete
import com.example.baseballscoresheet.ui.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import com.example.baseballscoresheet.ui.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Place
import com.example.baseballscoresheet.ui.icons.outlined.RestartAlt
import com.example.baseballscoresheet.ui.icons.outlined.SettingsBrightness
import androidx.compose.material.icons.outlined.Share
import com.example.baseballscoresheet.ui.icons.outlined.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.theme.LocalRefinedUi
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.baseballscoresheet.BuildConfig
import com.example.baseballscoresheet.data.AppBackupData
import com.example.baseballscoresheet.data.AppUpdateCheckResult
import com.example.baseballscoresheet.data.AppUpdateChecker
import com.example.baseballscoresheet.data.AppUpdateInfo
import com.example.baseballscoresheet.data.BackupCategory
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.AppThemeColor
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.data.ThemeMode
import com.example.baseballscoresheet.data.TournamentRuleConfig
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.theme.themeColorSwatch
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.util.InputSizeLimitExceededException
import com.example.baseballscoresheet.util.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAX_BACKUP_JSON_BYTES = 20L * 1024L * 1024L

private enum class PendingExportMode {
    SAVE_FILE,
    SHARE
}

@Composable
fun SettingsScreen(
    repository: DataRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory(repository))
    val appSettings by viewModel.appSettings.collectAsState()
    val summary by viewModel.currentSummary.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingImportBackup by remember { mutableStateOf<AppBackupData?>(null) }
    var pendingExportMode by remember { mutableStateOf<PendingExportMode?>(null) }
    var selectedExportCategories by androidx.compose.runtime.saveable.rememberSaveable(
        stateSaver = androidx.compose.runtime.saveable.listSaver(
            save = { set -> set.map { it.name } },
            restore = { list -> list.mapNotNull { name -> BackupCategory.entries.find { it.name == name } }.toSet() }
        )
    ) { mutableStateOf(BackupCategory.entries.toSet()) }
    var isProcessing by remember { mutableStateOf(false) }
    var editingSymbolCategory by remember { mutableStateOf<SymbolCategory?>(null) }
    var editingMasterType by remember { mutableStateOf<MasterListType?>(null) }
    var showResetSymbolsDialog by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var availableUpdateDialogInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessing = true
            try {
                val jsonText = viewModel.exportSelectedData(selectedExportCategories)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                        out.write(jsonText.toByteArray(Charsets.UTF_8))
                    } ?: error("保存先を開けませんでした")
                }
                AppToast.show("バックアップを保存しました")
            } catch (_: Exception) {
                AppToast.show("バックアップの保存に失敗しました")
            } finally {
                isProcessing = false
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessing = true
            try {
                val jsonText = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        SecurityUtils.readTextWithLimit(stream, MAX_BACKUP_JSON_BYTES)
                    }
                }
                val parsed = jsonText?.let { viewModel.parseBackupData(it) }
                if (parsed == null) {
                    AppToast.show("バックアップファイルの形式が正しくありません")
                } else {
                    pendingImportBackup = parsed
                }
            } catch (_: InputSizeLimitExceededException) {
                AppToast.show("ファイルサイズが大きすぎます（上限 20MB）")
            } catch (_: Exception) {
                AppToast.show("バックアップファイルの読み込みに失敗しました")
            } finally {
                isProcessing = false
            }
        }
    }

    val appVersionInfo = remember { resolveAppVersionInfo() }

    SettingsScreenContent(
        themeMode = appSettings.themeMode,
        themeColor = appSettings.themeColor,
        useRefinedUi = appSettings.useRefinedUi,
        defaultSheetInnings = appSettings.defaultSheetInnings,
        scoreInputMode = appSettings.scoreInputMode,
        scorebookSymbols = appSettings.scorebookSymbols,
        savedLocations = appSettings.savedLocations,
        savedTournaments = appSettings.savedTournaments,
        tournamentRules = appSettings.tournamentRules,
        summary = summary,
        appVersionInfo = appVersionInfo,
        autoCheckAppUpdate = appSettings.autoCheckAppUpdate,
        autoBackupSection = {
            AutoBackupSettingsCard(
                repository = repository,
                appSettings = appSettings
            )
        },
        isCheckingUpdate = isCheckingUpdate,
        isProcessing = isProcessing,
        onBack = onBack,
        onSelectThemeMode = { viewModel.updateThemeMode(it) },
        onSelectThemeColor = { viewModel.updateThemeColor(it) },
        onToggleUseRefinedUi = { viewModel.updateUseRefinedUi(it) },
        onSelectDefaultSheetInnings = { viewModel.updateDefaultSheetInnings(it) },
        onSelectScoreInputMode = { viewModel.updateScoreInputMode(it) },
        onToggleAutoCheckAppUpdate = { viewModel.updateAutoCheckAppUpdate(it) },
        onCheckUpdateNowClick = {
            if (!isCheckingUpdate) {
                scope.launch {
                    isCheckingUpdate = true
                    try {
                        when (val result = AppUpdateChecker.checkForUpdate(context, forceRefresh = true)) {
                            is AppUpdateCheckResult.UpdateAvailable -> {
                                availableUpdateDialogInfo = result.info
                            }
                            AppUpdateCheckResult.UpToDate -> {
                                AppToast.show("最新バージョンです")
                            }
                            AppUpdateCheckResult.Failed -> {
                                AppToast.show("更新を確認できませんでした")
                            }
                        }
                    } finally {
                        isCheckingUpdate = false
                    }
                }
            }
        },
        onEditSymbolCategory = { editingSymbolCategory = it },
        onResetSymbolsClick = { showResetSymbolsDialog = true },
        onManageMasterList = { editingMasterType = it },
        onExportClick = {
            selectedExportCategories = BackupCategory.entries.toSet()
            pendingExportMode = PendingExportMode.SAVE_FILE
        },
        onShareBackupClick = {
            selectedExportCategories = BackupCategory.entries.toSet()
            pendingExportMode = PendingExportMode.SHARE
        },
        onImportClick = {
            importLauncher.safeLaunch(arrayOf("application/json", "text/plain", "*/*"), context)
        },
        onCopyVersionInfo = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("アプリバージョン情報", appVersionInfo.copyText))
            AppToast.show("バージョン情報をコピーしました")
        },
        modifier = modifier
    )

    pendingExportMode?.let { mode ->
        AppFormBottomSheet(
            title = if (mode == PendingExportMode.SAVE_FILE) {
                "書き出すデータを選択"
            } else {
                "共有するデータを選択"
            },
            subtitle = "含める項目にチェックを入れてください（成績を渡さない場合は「試合記録・スコア・成績」のチェックを外します）。",
            onDismiss = { pendingExportMode = null },
            confirmText = if (mode == PendingExportMode.SAVE_FILE) "保存先を選択" else "共有する",
            confirmEnabled = selectedExportCategories.isNotEmpty(),
            onConfirm = {
                val categoriesToExport = selectedExportCategories
                pendingExportMode = null
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.JAPAN).format(Date())
                if (mode == PendingExportMode.SAVE_FILE) {
                    exportLauncher.safeLaunch("bebomane_backup_$timestamp.json", context)
                } else {
                    scope.launch {
                        isProcessing = true
                        try {
                            val jsonText = viewModel.exportSelectedData(categoriesToExport)
                            val shareFile = withContext(Dispatchers.IO) {
                                ShareFileHelper.createSharedFile(
                                    context = context,
                                    subDir = "backup",
                                    rawFileName = "bebomane_backup_$timestamp",
                                    extension = "json"
                                ).apply {
                                    writeText(jsonText, Charsets.UTF_8)
                                }
                            }
                            val shared = ShareFileHelper.shareFile(
                                context = context,
                                file = shareFile,
                                mimeType = "application/json",
                                chooserTitle = "バックアップファイルを共有",
                                subject = "ベボマネ バックアップ ($timestamp)"
                            )
                            if (!shared) {
                                AppToast.show("バックアップの共有に失敗しました")
                            }
                        } catch (_: Exception) {
                            AppToast.show("バックアップの共有に失敗しました")
                        } finally {
                            isProcessing = false
                        }
                    }
                }
            }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                BackupCategory.entries.forEach { category ->
                    val checked = category in selectedExportCategories
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedExportCategories = if (checked) {
                                    selectedExportCategories - category
                                } else {
                                    selectedExportCategories + category
                                }
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                selectedExportCategories = if (isChecked) {
                                    selectedExportCategories + category
                                } else {
                                    selectedExportCategories - category
                                }
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = category.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    pendingImportBackup?.let { backup ->
        BackupRestoreSheet(
            backup = backup,
            onConfirmRestore = { selectedCats ->
                val target = backup
                pendingImportBackup = null
                scope.launch {
                    isProcessing = true
                    try {
                        val ok = viewModel.importSelectedData(target, selectedCats)
                        AppToast.show(if (ok) "選択した${selectedCats.size}項目を復元しました" else "復元に失敗しました")
                    } catch (_: Exception) {
                        AppToast.show("復元中にエラーが発生しました")
                    } finally {
                        isProcessing = false
                    }
                }
            },
            onDismiss = { pendingImportBackup = null }
        )
    }

    editingSymbolCategory?.let { category ->
        SymbolEditDialog(
            category = category,
            currentSymbols = appSettings.scorebookSymbols,
            onDismiss = { editingSymbolCategory = null },
            onSave = { updated ->
                viewModel.updateScorebookSymbols(updated)
                editingSymbolCategory = null
                AppToast.show("スコアブック記号を保存しました")
            }
        )
    }

    editingMasterType?.let { type ->
        when (type) {
            MasterListType.LOCATION -> {
                MasterListManageDialog(
                    type = type,
                    items = appSettings.savedLocations,
                    onDismiss = { editingMasterType = null },
                    onAdd = { name -> viewModel.addSavedLocation(name) },
                    onRename = { oldName, newName -> viewModel.renameSavedLocation(oldName, newName) },
                    onRemove = { name -> viewModel.removeSavedLocation(name) }
                )
            }
            MasterListType.TOURNAMENT -> {
                TournamentMasterManageSheet(
                    tournaments = appSettings.savedTournaments,
                    rules = appSettings.tournamentRules,
                    onDismiss = { editingMasterType = null },
                    onAddTournamentName = { name -> viewModel.addSavedTournament(name) },
                    onRenameTournament = { oldName, newName -> viewModel.renameSavedTournament(oldName, newName) },
                    onRemoveTournament = { name -> viewModel.removeSavedTournament(name) },
                    onSaveTournamentRule = { rule, oldName -> viewModel.saveTournamentRule(rule, oldName) },
                    onClearTournamentRule = { name -> viewModel.clearTournamentRule(name) }
                )
            }
        }
    }

    if (showResetSymbolsDialog) {
        AlertDialog(
            onDismissRequest = { showResetSymbolsDialog = false },
            title = { Text("記号を初期値に戻しますか？") },
            text = {
                Text(
                    "カスタマイズしたスコアブック記号をすべて標準の初期値に戻します。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.resetScorebookSymbols()
                        showResetSymbolsDialog = false
                        AppToast.show("記号を初期値に戻しました")
                    }
                ) {
                    Text("初期値に戻す", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetSymbolsDialog = false }) {
                    Text("キャンセル")
                }
            }
        )
    }

    availableUpdateDialogInfo?.let { updateInfo ->
        AlertDialog(
            onDismissRequest = { availableUpdateDialogInfo = null },
            title = { Text("新しいバージョン v${updateInfo.latestVersion} が公開されています") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (updateInfo.summary.isNotBlank()) {
                        Text(
                            text = updateInfo.summary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Text(
                        text = "GitHub Releases ページをブラウザで開き、最新版の APK をダウンロードして上書きインストールしてください。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        availableUpdateDialogInfo = null
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(updateInfo.releaseUrl))
                            context.startActivity(intent)
                        }.onFailure {
                            AppToast.show("ブラウザを開けませんでした")
                        }
                    }
                ) {
                    Text("Releases を開く")
                }
            },
            dismissButton = {
                TextButton(onClick = { availableUpdateDialogInfo = null }) {
                    Text("閉じる")
                }
            }
        )
    }
}

private enum class SymbolCategory(val title: String) {
    PITCH("投球記号"),
    BATTING("打撃・三振・四死球"),
    RUNNING_FIELDING("走塁・守備・交代")
}

private enum class MasterListType(
    val title: String,
    val placeholder: String,
    val emptyMessage: String
) {
    LOCATION("球場・場所", "例: 中央小学校", "登録済みの球場はありません"),
    TOURNAMENT("大会名", "例: 春季大会、市民リーグ", "登録済みの大会名はありません")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SettingsScreenContent(
    themeMode: ThemeMode,
    themeColor: AppThemeColor,
    useRefinedUi: Boolean = false,
    defaultSheetInnings: Int,
    scoreInputMode: com.example.baseballscoresheet.data.ScoreInputMode = com.example.baseballscoresheet.data.ScoreInputMode.STANDARD,
    scorebookSymbols: ScorebookSymbols,
    savedLocations: List<String>,
    savedTournaments: List<String>,
    tournamentRules: List<TournamentRuleConfig> = emptyList(),
    summary: BackupDataSummary,
    appVersionInfo: AppVersionInfo,
    autoCheckAppUpdate: Boolean = true,
    isCheckingUpdate: Boolean = false,
    isProcessing: Boolean,
    onBack: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectThemeColor: (AppThemeColor) -> Unit,
    onToggleUseRefinedUi: (Boolean) -> Unit = {},
    onSelectDefaultSheetInnings: (Int) -> Unit,
    onSelectScoreInputMode: (com.example.baseballscoresheet.data.ScoreInputMode) -> Unit = {},
    onToggleAutoCheckAppUpdate: (Boolean) -> Unit = {},
    onCheckUpdateNowClick: () -> Unit = {},
    onEditSymbolCategory: (SymbolCategory) -> Unit,
    onResetSymbolsClick: () -> Unit,
    onManageMasterList: (MasterListType) -> Unit,
    onExportClick: () -> Unit,
    onShareBackupClick: () -> Unit,
    onImportClick: () -> Unit,
    onCopyVersionInfo: () -> Unit = {},
    autoBackupSection: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("アプリ設定") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
            val refined = LocalRefinedUi.current
            var searchQuery by remember { mutableStateOf("") }
            var selectedCategory by remember { mutableStateOf(SettingsCategory.ALL) }
            val showAppearance = matchesSettingsFilter(
                selectedCategory = selectedCategory,
                targetCategory = SettingsCategory.APPEARANCE,
                query = searchQuery,
                keywords = listOf(
                    "カラーテーマ", "自動", "ライト", "ダーク",
                    "テーマカラー", "新デザインUI", "プレビュー", "角丸", "余白", "文字拡大"
                )
            )
            val showScoring = matchesSettingsFilter(
                selectedCategory = selectedCategory,
                targetCategory = SettingsCategory.SCORING,
                query = searchQuery,
                keywords = "スコアシート 記号設定 スコア入力モード 基本イニング枠数 延長 スコアブック記号 ボール ストライク ファウル 三振 四球 死球 盗塁 暴投 併殺 初期値"
                    .split(' ')
            )
            val showTournament = matchesSettingsFilter(
                selectedCategory = selectedCategory,
                targetCategory = SettingsCategory.TOURNAMENT,
                query = searchQuery,
                keywords = listOf(
                    "球場", "場所", "大会マスタ", "大会名", "ルール", "事前登録", "チーム"
                )
            )
            val showBackup = matchesSettingsFilter(
                selectedCategory = selectedCategory,
                targetCategory = SettingsCategory.DATA,
                query = searchQuery,
                keywords = listOf(
                    "データバックアップ", "復元", "JSON", "エクスポート", "インポート",
                    "共有", "Drive", "LINE", "自動バックアップ", "フォルダ", "保存データ"
                )
            )
            val showUpdate = matchesSettingsFilter(
                selectedCategory = selectedCategory,
                targetCategory = SettingsCategory.DATA,
                query = searchQuery,
                keywords = listOf(
                    "アップデート", "自動確認", "バージョン", "version.json", "新バージョン"
                )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (refined) 12.dp else 16.dp, vertical = if (refined) 10.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (refined) 10.dp else 16.dp)
            ) {
                SettingsSearchAndCategoryBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    selectedCategory = selectedCategory,
                    onCategorySelected = { selectedCategory = it }
                )

                if (listOf(showAppearance, showScoring, showTournament, showBackup, showUpdate).none { it }) {
                    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "「$searchQuery」に一致する設定が見つかりませんでした。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(AppSpacing.lg)
                        )
                    }
                }

            // テーマ設定カード
            // カラーテーマ＆テーマカラー設定カード（省スペース構成）
            if (showAppearance) FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    // カラーテーマ（横3分割セグメント）
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        Text(
                            text = "カラーテーマ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        val modeOptions = listOf(
                            Triple(ThemeMode.SYSTEM, "自動", Icons.Outlined.SettingsBrightness),
                            Triple(ThemeMode.LIGHT, "ライト", Icons.Outlined.LightMode),
                            Triple(ThemeMode.DARK, "ダーク", Icons.Outlined.DarkMode)
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            modeOptions.forEachIndexed { index, (mode, label, icon) ->
                                SegmentedButton(
                                    selected = themeMode == mode,
                                    onClick = { onSelectThemeMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = modeOptions.size
                                    ),
                                    icon = {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // テーマカラー（丸スウォッチ1行＋選択色名表示）
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "テーマカラー",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = themeColor.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppThemeColor.entries.forEach { colorOption ->
                                val swatch = themeColorSwatch(colorOption)
                                val isSelected = themeColor == colorOption
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .then(
                                            if (isSelected) {
                                                Modifier.border(
                                                    width = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = CircleShape
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable { onSelectThemeColor(colorOption) }
                                        .semantics { contentDescription = colorOption.label },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(swatch)
                                            .border(
                                                width = 1.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 新デザインUI（プレビュー）切替
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "新デザインUI（プレビュー）",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "角丸・余白・ボトムシート・文字拡大対応の新UIを試せます（いつでも元に戻せます）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = useRefinedUi,
                            onCheckedChange = onToggleUseRefinedUi
                        )
                    }
                }
            }

            // スコアシート用紙・記号設定カード
            if (showScoring) FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "スコアシート・記号設定",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "チームの方針に合わせて基本イニング数やスコアブック記号をカスタマイズできます。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "スコア入力モード",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        val inputModes = com.example.baseballscoresheet.data.ScoreInputMode.entries
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            inputModes.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = scoreInputMode == mode,
                                    onClick = { onSelectScoreInputMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = inputModes.size
                                    ),
                                    label = {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                )
                            }
                        }
                        Text(
                            text = scoreInputMode.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "基本イニング枠数",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AppSettings.SHEET_INNING_OPTIONS.forEach { innings ->
                                FilterChip(
                                    selected = defaultSheetInnings == innings,
                                    onClick = { onSelectDefaultSheetInnings(innings) },
                                    label = { Text("${innings}回") }
                                )
                            }
                        }
                        Text(
                            text = "※ 試合が設定イニングを超えた場合は自動で延長列が追加されます。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "スコアブック記号",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        SymbolCategoryRow(
                            title = SymbolCategory.PITCH.title,
                            summary = "ボール ${scorebookSymbols.ball} / 見逃し ${scorebookSymbols.calledStrike} / 空振り ${scorebookSymbols.swingingStrike} / ファウル ${scorebookSymbols.foul}",
                            onClick = { onEditSymbolCategory(SymbolCategory.PITCH) }
                        )
                        SymbolCategoryRow(
                            title = SymbolCategory.BATTING.title,
                            summary = "空三振 ${scorebookSymbols.strikeoutSwinging} / 見三振 ${scorebookSymbols.strikeoutLooking} / 四球 ${scorebookSymbols.walk} / 死球 ${scorebookSymbols.hitByPitch}",
                            onClick = { onEditSymbolCategory(SymbolCategory.BATTING) }
                        )
                        SymbolCategoryRow(
                            title = SymbolCategory.RUNNING_FIELDING.title,
                            summary = "盗塁 ${scorebookSymbols.stolenBase} / 盗塁死 ${scorebookSymbols.caughtStealing} / 暴投 ${scorebookSymbols.wildPitch} / 併殺 ${scorebookSymbols.doublePlay}",
                            onClick = { onEditSymbolCategory(SymbolCategory.RUNNING_FIELDING) }
                        )
                    }

                    OutlinedButton(
                        onClick = onResetSymbolsClick,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("記号を初期値に戻す")
                    }
                }
            }

            // 球場・大会名の事前登録カード
            if (showTournament) SavedMasterListCard(
                savedLocations = savedLocations,
                savedTournaments = savedTournaments,
                tournamentRules = tournamentRules,
                onManageLocations = { onManageMasterList(MasterListType.LOCATION) },
                onManageTournaments = { onManageMasterList(MasterListType.TOURNAMENT) }
            )

            // バックアップ・復元カード
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudUpload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "データバックアップ・復元",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Text(
                        text = "アプリ内の全データ（自チーム・年度別チーム設定・選手/コーチの年度所属・練習計画・ドリルノート・試合記録・設定）を1つのJSONファイルに書き出せます。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "現在の保存データ",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "チーム ${summary.teamCount}件 / 選手 ${summary.playerCount}名 / コーチ ${summary.coachCount}名",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "出欠 ${summary.attendanceRecordCount}件 / 車両 ${summary.vehicleCount}台 / 配車 ${summary.dispatchPlanCount}件",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "練習計画 ${summary.practicePlanCount}件 / ドリルノート ${summary.drillNoteCount}件",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "試合記録 ${summary.gameCount}件 / スタメン案 ${summary.lineupPlanCount}件",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    if (isProcessing) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    Button(
                        onClick = onExportClick,
                        enabled = !isProcessing,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.Upload, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("バックアップを保存（エクスポート）")
                    }

                    OutlinedButton(
                        onClick = onShareBackupClick,
                        enabled = !isProcessing,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("バックアップを共有（Drive / LINE 等）")
                    }

                    OutlinedButton(
                        onClick = onImportClick,
                        enabled = !isProcessing,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("バックアップから復元（インポート）")
                    }

                    // 自動バックアップ（フォルダ自動書き出し）セクション
                    autoBackupSection()

                    Text(
                        text = "※ 個人情報保護のため、Android 標準の自動バックアップは無効にしています。機種変更や故障に備え、上の「自動バックアップ」でフォルダへ自動書き出しするか、定期的に「バックアップを保存」または「共有」から Google Drive などへ退避してください。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // アップデート設定カード
            if (showUpdate) FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    Text(
                        text = "アップデート",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "起動時にアップデートを自動確認",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "新バージョン確認（version.json）のみ通信します。チーム・選手・試合データの外部送信は一切行いません。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoCheckAppUpdate,
                            onCheckedChange = onToggleAutoCheckAppUpdate
                        )
                    }
                    OutlinedButton(
                        onClick = onCheckUpdateNowClick,
                        enabled = !isCheckingUpdate && !isProcessing,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("アップデートを確認中...")
                        } else {
                            Text("今すぐアップデートを確認")
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onCopyVersionInfo)
                    .padding(vertical = AppSpacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = appVersionInfo.primaryLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (appVersionInfo.detailLine.isNotBlank()) {
                    Text(
                        text = appVersionInfo.detailLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                }
            }
            }
        }
    }
}

internal data class AppVersionInfo(
    val versionName: String,
    val versionCode: Int,
    val buildDate: String = "",
    val gitRevision: String = "",
    val buildType: String = "release"
) {
    val primaryLine: String
        get() {
            val versionPart = versionName.ifBlank { "unknown" }
            val buildTypeSuffix = if (buildType.isNotBlank() && buildType != "release") " [$buildType]" else ""
            return "ベボマネ v$versionPart (build $versionCode)$buildTypeSuffix"
        }

    val detailLine: String
        get() {
            val parts = mutableListOf<String>()
            if (buildDate.isNotBlank()) parts.add("${buildDate} 版")
            if (gitRevision.isNotBlank() && gitRevision != "unknown") parts.add("rev $gitRevision")
            return parts.joinToString(" ・ ")
        }

    val copyText: String
        get() = listOf(primaryLine, detailLine).filter { it.isNotBlank() }.joinToString("\n")
}

private fun resolveAppVersionInfo(): AppVersionInfo {
    return AppVersionInfo(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        buildType = BuildConfig.BUILD_TYPE
    )
}

@Composable
private fun SymbolCategoryRow(
    title: String,
    summary: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = "$title を編集",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private data class SymbolFieldSpec(
    val label: String,
    val value: String,
    val update: (ScorebookSymbols, String) -> ScorebookSymbols
)

@Composable
private fun SymbolEditDialog(
    category: SymbolCategory,
    currentSymbols: ScorebookSymbols,
    onDismiss: () -> Unit,
    onSave: (ScorebookSymbols) -> Unit
) {
    var draft by remember(category, currentSymbols) { mutableStateOf(currentSymbols) }
    val defaults = remember { ScorebookSymbols() }

    val fields = when (category) {
        SymbolCategory.PITCH -> listOf(
            SymbolFieldSpec("ボール", draft.ball) { s, v -> s.copy(ball = v) },
            SymbolFieldSpec("見逃しストライク", draft.calledStrike) { s, v -> s.copy(calledStrike = v) },
            SymbolFieldSpec("空振りストライク", draft.swingingStrike) { s, v -> s.copy(swingingStrike = v) },
            SymbolFieldSpec("ファウル", draft.foul) { s, v -> s.copy(foul = v) },
            SymbolFieldSpec("バント空振り", draft.buntSwingStrike) { s, v -> s.copy(buntSwingStrike = v) },
            SymbolFieldSpec("バントファウル", draft.buntFoul) { s, v -> s.copy(buntFoul = v) }
        )
        SymbolCategory.BATTING -> listOf(
            SymbolFieldSpec("空振り三振", draft.strikeoutSwinging) { s, v -> s.copy(strikeoutSwinging = v) },
            SymbolFieldSpec("見逃し三振", draft.strikeoutLooking) { s, v -> s.copy(strikeoutLooking = v) },
            SymbolFieldSpec("振り逃げ三振", draft.droppedThirdStrike) { s, v -> s.copy(droppedThirdStrike = v) },
            SymbolFieldSpec("スリーバント失敗", draft.threeBuntStrikeout) { s, v -> s.copy(threeBuntStrikeout = v) },
            SymbolFieldSpec("四球（フォアボール）", draft.walk) { s, v -> s.copy(walk = v) },
            SymbolFieldSpec("敬遠", draft.intentionalWalk) { s, v -> s.copy(intentionalWalk = v) },
            SymbolFieldSpec("死球（デッドボール）", draft.hitByPitch) { s, v -> s.copy(hitByPitch = v) },
            SymbolFieldSpec("犠打（送りバント）", draft.sacrificeBunt) { s, v -> s.copy(sacrificeBunt = v) },
            SymbolFieldSpec("犠打失敗", draft.sacrificeBuntFail) { s, v -> s.copy(sacrificeBuntFail = v) },
            SymbolFieldSpec("犠飛", draft.sacrificeFly) { s, v -> s.copy(sacrificeFly = v) },
            SymbolFieldSpec("単打", draft.singleHit) { s, v -> s.copy(singleHit = v) },
            SymbolFieldSpec("二塁打", draft.doubleHit) { s, v -> s.copy(doubleHit = v) },
            SymbolFieldSpec("三塁打", draft.tripleHit) { s, v -> s.copy(tripleHit = v) },
            SymbolFieldSpec("本塁打", draft.homeRun) { s, v -> s.copy(homeRun = v) },
            SymbolFieldSpec("ランニング本塁打", draft.runningHomeRun) { s, v -> s.copy(runningHomeRun = v) },
            SymbolFieldSpec("バントヒット", draft.buntHit) { s, v -> s.copy(buntHit = v) },
            SymbolFieldSpec("ポテンヒット", draft.texasHit) { s, v -> s.copy(texasHit = v) }
        )
        SymbolCategory.RUNNING_FIELDING -> listOf(
            SymbolFieldSpec("盗塁", draft.stolenBase) { s, v -> s.copy(stolenBase = v) },
            SymbolFieldSpec("盗塁死", draft.caughtStealing) { s, v -> s.copy(caughtStealing = v) },
            SymbolFieldSpec("重盗／ディレード", draft.doubleSteal) { s, v -> s.copy(doubleSteal = v) },
            SymbolFieldSpec("暴投（WP）", draft.wildPitch) { s, v -> s.copy(wildPitch = v) },
            SymbolFieldSpec("捕逸（PB）", draft.passedBall) { s, v -> s.copy(passedBall = v) },
            SymbolFieldSpec("ボーク", draft.balk) { s, v -> s.copy(balk = v) },
            SymbolFieldSpec("ボールデッド", draft.ballDead) { s, v -> s.copy(ballDead = v) },
            SymbolFieldSpec("牽制", draft.pickoff) { s, v -> s.copy(pickoff = v) },
            SymbolFieldSpec("タッチアウト", draft.touchOut) { s, v -> s.copy(touchOut = v) },
            SymbolFieldSpec("フォースアウト", draft.forceOut) { s, v -> s.copy(forceOut = v) },
            SymbolFieldSpec("併殺（DP）", draft.doublePlay) { s, v -> s.copy(doublePlay = v) },
            SymbolFieldSpec("三重殺（TP）", draft.triplePlay) { s, v -> s.copy(triplePlay = v) },
            SymbolFieldSpec("野選（FC）", draft.fieldersChoice) { s, v -> s.copy(fieldersChoice = v) },
            SymbolFieldSpec("失策（エラー）", draft.error) { s, v -> s.copy(error = v) },
            SymbolFieldSpec("打撃妨害", draft.interference) { s, v -> s.copy(interference = v) },
            SymbolFieldSpec("守備妨害", draft.illegalPlay) { s, v -> s.copy(illegalPlay = v) },
            SymbolFieldSpec("走塁妨害", draft.obstruction) { s, v -> s.copy(obstruction = v) },
            SymbolFieldSpec("代打", draft.pinchHitter) { s, v -> s.copy(pinchHitter = v) },
            SymbolFieldSpec("代走", draft.pinchRunner) { s, v -> s.copy(pinchRunner = v) },
            SymbolFieldSpec("投手交代", draft.pitcherChange) { s, v -> s.copy(pitcherChange = v) }
        )
    }

    AppFormBottomSheet(
        title = "${category.title}の編集",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = {
            val sanitized = draft.copy(
                ball = draft.ball.trim().ifEmpty { defaults.ball },
                calledStrike = draft.calledStrike.trim().ifEmpty { defaults.calledStrike },
                swingingStrike = draft.swingingStrike.trim().ifEmpty { defaults.swingingStrike },
                foul = draft.foul.trim().ifEmpty { defaults.foul },
                buntSwingStrike = draft.buntSwingStrike.trim().ifEmpty { defaults.buntSwingStrike },
                buntFoul = draft.buntFoul.trim().ifEmpty { defaults.buntFoul },
                strikeoutSwinging = draft.strikeoutSwinging.trim().ifEmpty { defaults.strikeoutSwinging },
                strikeoutLooking = draft.strikeoutLooking.trim().ifEmpty { defaults.strikeoutLooking },
                droppedThirdStrike = draft.droppedThirdStrike.trim().ifEmpty { defaults.droppedThirdStrike },
                threeBuntStrikeout = draft.threeBuntStrikeout.trim().ifEmpty { defaults.threeBuntStrikeout },
                walk = draft.walk.trim().ifEmpty { defaults.walk },
                intentionalWalk = draft.intentionalWalk.trim().ifEmpty { defaults.intentionalWalk },
                hitByPitch = draft.hitByPitch.trim().ifEmpty { defaults.hitByPitch },
                sacrificeBunt = draft.sacrificeBunt.trim().ifEmpty { defaults.sacrificeBunt },
                sacrificeBuntFail = draft.sacrificeBuntFail.trim().ifEmpty { defaults.sacrificeBuntFail },
                sacrificeFly = draft.sacrificeFly.trim().ifEmpty { defaults.sacrificeFly },
                singleHit = draft.singleHit.trim().ifEmpty { defaults.singleHit },
                doubleHit = draft.doubleHit.trim().ifEmpty { defaults.doubleHit },
                tripleHit = draft.tripleHit.trim().ifEmpty { defaults.tripleHit },
                homeRun = draft.homeRun.trim().ifEmpty { defaults.homeRun },
                runningHomeRun = draft.runningHomeRun.trim().ifEmpty { defaults.runningHomeRun },
                buntHit = draft.buntHit.trim().ifEmpty { defaults.buntHit },
                texasHit = draft.texasHit.trim().ifEmpty { defaults.texasHit },
                stolenBase = draft.stolenBase.trim().ifEmpty { defaults.stolenBase },
                caughtStealing = draft.caughtStealing.trim().ifEmpty { defaults.caughtStealing },
                doubleSteal = draft.doubleSteal.trim().ifEmpty { defaults.doubleSteal },
                wildPitch = draft.wildPitch.trim().ifEmpty { defaults.wildPitch },
                passedBall = draft.passedBall.trim().ifEmpty { defaults.passedBall },
                balk = draft.balk.trim().ifEmpty { defaults.balk },
                ballDead = draft.ballDead.trim().ifEmpty { defaults.ballDead },
                pickoff = draft.pickoff.trim().ifEmpty { defaults.pickoff },
                touchOut = draft.touchOut.trim().ifEmpty { defaults.touchOut },
                forceOut = draft.forceOut.trim().ifEmpty { defaults.forceOut },
                doublePlay = draft.doublePlay.trim().ifEmpty { defaults.doublePlay },
                triplePlay = draft.triplePlay.trim().ifEmpty { defaults.triplePlay },
                fieldersChoice = draft.fieldersChoice.trim().ifEmpty { defaults.fieldersChoice },
                error = draft.error.trim().ifEmpty { defaults.error },
                interference = draft.interference.trim().ifEmpty { defaults.interference },
                illegalPlay = draft.illegalPlay.trim().ifEmpty { defaults.illegalPlay },
                obstruction = draft.obstruction.trim().ifEmpty { defaults.obstruction },
                pinchHitter = draft.pinchHitter.trim().ifEmpty { defaults.pinchHitter },
                pinchRunner = draft.pinchRunner.trim().ifEmpty { defaults.pinchRunner },
                pitcherChange = draft.pitcherChange.trim().ifEmpty { defaults.pitcherChange }
            )
            onSave(sanitized)
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            fields.forEach { spec ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = spec.label,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = spec.value,
                        onValueChange = { input ->
                            draft = spec.update(draft, input.take(6))
                        },
                        singleLine = true,
                        shape = AppInputFieldShape,
                        modifier = Modifier.width(104.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedMasterListCard(
    savedLocations: List<String>,
    savedTournaments: List<String>,
    tournamentRules: List<TournamentRuleConfig> = emptyList(),
    onManageLocations: () -> Unit,
    onManageTournaments: () -> Unit
) {
    fun buildSummary(items: List<String>, emptyText: String): String {
        if (items.isEmpty()) return emptyText
        val preview = items.take(3).joinToString(" / ")
        return if (items.size > 3) "$preview ほか${items.size - 3}件" else preview
    }

    val configuredRuleCount = remember(savedTournaments, tournamentRules) {
        val savedSet = savedTournaments.map { it.trim() }.toSet()
        tournamentRules.count { it.tournamentName.trim() in savedSet }
    }

    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Place,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "球場・大会マスタの登録",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = "よく使う球場や大会ごとのルール一式を登録しておくと、試合作成時にワンタップで自動反映できます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SymbolCategoryRow(
                    title = "球場・場所 (${savedLocations.size}件)",
                    summary = buildSummary(savedLocations, "未登録（タップして追加・管理）"),
                    onClick = onManageLocations
                )
                SymbolCategoryRow(
                    title = "大会マスタ (${savedTournaments.size}件・ルール${configuredRuleCount}件)",
                    summary = buildSummary(savedTournaments, "未登録（タップして大会名・ルールを管理）"),
                    onClick = onManageTournaments
                )
            }
        }
    }
}

@Composable
private fun MasterListManageDialog(
    type: MasterListType,
    items: List<String>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
    onRename: (oldName: String, newName: String) -> Unit,
    onRemove: (String) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var editingItem by remember { mutableStateOf<String?>(null) }
    var editText by remember { mutableStateOf("") }

    fun submitAdd() {
        val trimmed = inputText.trim()
        if (trimmed.isNotEmpty()) {
            onAdd(trimmed)
            inputText = ""
        }
    }

    AppFormBottomSheet(
        title = "${type.title}の管理 (${items.size}件)",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(type.placeholder) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitAdd() }),
                    shape = AppInputFieldShape,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalIconButton(
                    onClick = { submitAdd() },
                    enabled = inputText.isNotBlank()
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "追加")
                }
            }

            HorizontalDivider()

            if (items.isEmpty()) {
                Text(
                    text = type.emptyMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items.forEach { item ->
                        val isEditing = editingItem == item
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isEditing) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    OutlinedTextField(
                                        value = editText,
                                        onValueChange = { editText = it },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(
                                            onDone = {
                                                if (editText.isNotBlank()) {
                                                    onRename(item, editText)
                                                }
                                                editingItem = null
                                            }
                                        ),
                                        shape = AppInputFieldShape,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (editText.isNotBlank()) {
                                                onRename(item, editText)
                                            }
                                            editingItem = null
                                        },
                                        enabled = editText.isNotBlank()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "保存",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = { editingItem = null }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "キャンセル"
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            editingItem = item
                                            editText = item
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = "${item}を編集",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    var pendingDeleteItem by remember(item) { mutableStateOf(false) }
                                    IconButton(
                                        onClick = { pendingDeleteItem = true },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "${item}を削除",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    if (pendingDeleteItem) {
                                        com.example.baseballscoresheet.ui.components.DeleteConfirmDialog(
                                            content = com.example.baseballscoresheet.ui.components.DeleteConfirmContent(
                                                title = "項目を削除しますか？",
                                                message = "「$item」を一覧から削除します。"
                                            ),
                                            onConfirm = {
                                                pendingDeleteItem = false
                                                onRemove(item)
                                            },
                                            onDismiss = { pendingDeleteItem = false }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    BaseballScoreSheetTheme {
        SettingsScreenContent(
            themeMode = ThemeMode.SYSTEM,
            themeColor = AppThemeColor.GREEN,
            defaultSheetInnings = AppSettings.DEFAULT_SHEET_INNINGS,
            scorebookSymbols = ScorebookSymbols(),
            savedLocations = listOf("中央小学校", "市民球場"),
            savedTournaments = listOf("春季大会", "市民リーグ"),
            summary = BackupDataSummary(
                teamCount = 2,
                playerCount = 15,
                coachCount = 5,
                practicePlanCount = 8,
                drillNoteCount = 6,
                gameCount = 3,
                lineupPlanCount = 4
            ),
            appVersionInfo = AppVersionInfo(
                versionName = "1.0.0",
                versionCode = 10000,
                buildDate = "2026-12-09",
                gitRevision = "a1b2c3d",
                buildType = "release"
            ),
            isProcessing = false,
            onBack = {},
            onSelectThemeMode = {},
            onSelectThemeColor = {},
            onSelectDefaultSheetInnings = {},
            onEditSymbolCategory = {},
            onResetSymbolsClick = {},
            onManageMasterList = {},
            onExportClick = {},
            onShareBackupClick = {},
            onImportClick = {}
        )
    }
}
