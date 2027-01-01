package com.example.baseballscoresheet.ui.setup

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.baseballscoresheet.ui.PositionUtils
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.safeLaunch
import com.example.baseballscoresheet.ui.icons.outlined.CameraAlt
import com.example.baseballscoresheet.ui.icons.outlined.PhotoLibrary
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.toPositionJapanese
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

private const val OCR_LOG_TAG = "LineupOcr"

/**
 * 相手チームスタメン表を写真撮影／画像選択し、ML Kit 日本語OCRで自動認識・整合性チェック・編集して一括登録するダイアログ。
 */
@OptIn(ExperimentalMaterial3Api::class)
private data class EditableOcrRow(
    val uid: Long,
    val row: ParsedLineupRow
)

private suspend fun awaitOcrResult(recognizer: TextRecognizer, image: InputImage): Text =
    suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { text ->
                if (cont.isActive) cont.resume(text)
            }
            .addOnFailureListener { e ->
                if (cont.isActive) cont.resumeWithException(e)
            }
            .addOnCanceledListener {
                if (cont.isActive) cont.cancel(CancellationException("OCR canceled"))
            }
    }

@Composable
fun LineupOcrImportDialog(
    teamName: String,
    expectedStarterCount: Int = 9,
    onDismiss: () -> Unit,
    onConfirmImport: (List<ParsedLineupRow>) -> Unit
) {
    val context = LocalContext.current
    var isRecognizing by remember { mutableStateOf(false) }
    var ocrErrorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var rawOcrText by rememberSaveable { mutableStateOf<String?>(null) }
    var parseResult by remember { mutableStateOf<LineupOcrParseResult?>(null) }
    val editableRows = remember { mutableStateListOf<EditableOcrRow>() }
    var nextRowUid by remember { mutableLongStateOf(1L) }
    fun wrapRow(row: ParsedLineupRow): EditableOcrRow = EditableOcrRow(uid = nextRowUid++, row = row)
    var pendingCaptureUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCaptureFilePath by rememberSaveable { mutableStateOf<String?>(null) }

    fun deleteTempCaptureFile(file: File?) {
        if (file != null) {
            runCatching { file.delete() }
        }
    }

    val scope = rememberCoroutineScope()
    val disposed = remember { AtomicBoolean(false) }
    var activeRecognizer by remember { mutableStateOf<TextRecognizer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            disposed.set(true)
            runCatching { activeRecognizer?.close() }
            activeRecognizer = null
        }
    }

    fun dismissDialog() {
        deleteTempCaptureFile(pendingCaptureFilePath?.let(::File))
        pendingCaptureFilePath = null
        pendingCaptureUriString = null
        onDismiss()
    }

    fun runOcrOnUri(uri: Uri, tempFileToDelete: File? = null) {
        if (isRecognizing) {
            deleteTempCaptureFile(tempFileToDelete)
            return
        }
        ocrErrorMessage = null
        rawOcrText = null
        isRecognizing = true
        scope.launch {
            var originalBitmap: Bitmap? = null
            var enhancedBitmap: Bitmap? = null
            val recycled = AtomicBoolean(false)
            fun recycleBitmapsOnce() {
                if (recycled.compareAndSet(false, true)) {
                    runCatching { enhancedBitmap?.recycle() }
                    runCatching { originalBitmap?.recycle() }
                    enhancedBitmap = null
                    originalBitmap = null
                }
            }
            val recognizer = TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
            activeRecognizer = recognizer
            try {
                val decoded = withContext(Dispatchers.IO) {
                    decodeSampledBitmapForOcr(context, uri, maxDimensionPx = OCR_MAX_DIMENSION_PX)?.also { d ->
                        originalBitmap = d.bitmap
                        enhancedBitmap = runCatching { enhanceBitmapForOcr(d.bitmap) }.getOrNull()
                    }
                }
                if (disposed.get()) return@launch

                val enhanced = enhancedBitmap
                val primaryImage = when {
                    decoded != null && enhanced != null ->
                        InputImage.fromBitmap(enhanced, decoded.rotationDegrees)
                    decoded != null ->
                        InputImage.fromBitmap(decoded.bitmap, decoded.rotationDegrees)
                    else -> InputImage.fromFilePath(context, uri)
                }

                val primaryVisionText = awaitOcrResult(recognizer, primaryImage)
                if (disposed.get()) return@launch

                var bestVisionText = primaryVisionText
                var bestParse = LineupOcrParser.parse(
                    extractOcrTextBoxes(primaryVisionText),
                    expectedStarterCount = expectedStarterCount
                )

                // 前処理画像でスタメン行が検出できなかった場合は元画像でも再試行し、より良い結果を採用する
                if (bestParse.detectedTableRowCount == 0 && decoded != null && enhancedBitmap != null) {
                    val fallbackImage = InputImage.fromBitmap(decoded.bitmap, decoded.rotationDegrees)
                    val fallbackVisionText = runCatching { awaitOcrResult(recognizer, fallbackImage) }.getOrNull()
                    if (disposed.get()) return@launch
                    if (fallbackVisionText != null) {
                        val fallbackParse = LineupOcrParser.parse(
                            extractOcrTextBoxes(fallbackVisionText),
                            expectedStarterCount = expectedStarterCount
                        )
                        val fallbackRaw = formatRawOcrText(fallbackVisionText)
                        val primaryRaw = formatRawOcrText(primaryVisionText)
                        val hasMoreRows = fallbackParse.detectedTableRowCount > bestParse.detectedTableRowCount
                        val recoveredTextFromEmpty =
                            bestParse.detectedTableRowCount == 0 && primaryRaw.isBlank() && fallbackRaw.isNotBlank()
                        if (hasMoreRows || recoveredTextFromEmpty) {
                            bestVisionText = fallbackVisionText
                            bestParse = fallbackParse
                        }
                    }
                }

                rawOcrText = formatRawOcrText(bestVisionText)
                parseResult = bestParse
                ocrErrorMessage = null
                editableRows.clear()
                editableRows.addAll(bestParse.rows.map(::wrapRow))
            } catch (e: CancellationException) {
                if (!disposed.get()) {
                    ocrErrorMessage = "OCR処理がキャンセルされました。もう一度お試しください。"
                }
                throw e
            } catch (e: Exception) {
                Log.e(OCR_LOG_TAG, "OCR failed for uri=$uri", e)
                if (!disposed.get()) {
                    val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    ocrErrorMessage = "OCR読み取りまたは画像読み込みに失敗しました。\n詳細: $detail"
                }
            } catch (e: OutOfMemoryError) {
                Log.e(OCR_LOG_TAG, "OutOfMemoryError while decoding OCR image: uri=$uri", e)
                if (!disposed.get()) {
                    val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "OutOfMemoryError"
                    ocrErrorMessage = "画像が大きすぎるためメモリ不足で読み込めませんでした。\n詳細: $detail"
                }
            } finally {
                recycleBitmapsOnce()
                runCatching { recognizer.close() }
                if (activeRecognizer === recognizer) {
                    activeRecognizer = null
                }
                if (!disposed.get()) {
                    isRecognizing = false
                }
                deleteTempCaptureFile(tempFileToDelete)
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uri = pendingCaptureUriString?.let(Uri::parse)
        val capturedFile = pendingCaptureFilePath?.let(::File)
        pendingCaptureUriString = null
        pendingCaptureFilePath = null
        if (success && uri != null) {
            runOcrOnUri(uri, tempFileToDelete = capturedFile)
        } else {
            deleteTempCaptureFile(capturedFile)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runOcrOnUri(uri)
        }
    }

    val fallbackGalleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runOcrOnUri(uri)
        }
    }

    fun launchGallery() {
        if (isRecognizing) return
        ocrErrorMessage = null
        val launched = photoPickerLauncher.safeLaunch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            context,
            fallbackMessage = "写真選択アプリが見つかりません"
        )
        if (!launched) {
            val fallbackOk = fallbackGalleryLauncher.safeLaunch("image/*", context)
            if (!fallbackOk) {
                Log.e(OCR_LOG_TAG, "Both PickVisualMedia and GetContent failed to launch")
                ocrErrorMessage = "写真選択アプリを起動できませんでした。端末の写真アプリ設定をご確認ください。"
            }
        }
    }

    fun launchCamera() {
        if (isRecognizing) return
        ocrErrorMessage = null
        var createdFile: File? = null
        try {
            val (file, uri) = createTempOcrPhotoFileAndUri(context)
            createdFile = file
            pendingCaptureFilePath = file.absolutePath
            pendingCaptureUriString = uri.toString()
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            Log.e(OCR_LOG_TAG, "Failed to launch camera", e)
            deleteTempCaptureFile(createdFile)
            pendingCaptureFilePath = null
            pendingCaptureUriString = null
            val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            ocrErrorMessage = "カメラを起動できませんでした。\n詳細: $detail"
        }
    }

    Dialog(
        onDismissRequest = ::dismissDialog,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("スタメン表 写真OCR取込", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = teamName.ifBlank { "相手チーム" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = ::dismissDialog) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                        }
                    },
                    actions = {
                        val validCount = editableRows.count { it.row.name.isNotBlank() }
                        Button(
                            onClick = {
                                val valid = editableRows.map { it.row }.filter { it.name.isNotBlank() }
                                if (valid.isEmpty()) {
                                    AppToast.show("登録する選手がありません")
                                } else {
                                    onConfirmImport(valid)
                                }
                            },
                            enabled = !isRecognizing && validCount > 0,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("登録 (${validCount}名)", fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // カメラ撮影・ギャラリー選択ボタン
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { launchCamera() },
                        enabled = !isRecognizing,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("カメラで撮影", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { launchGallery() },
                        enabled = !isRecognizing,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("写真を選択", fontWeight = FontWeight.Bold)
                    }
                }

                val currentErrorMessage = ocrErrorMessage
                if (!currentErrorMessage.isNullOrBlank()) {
                    OcrErrorCard(
                        message = currentErrorMessage,
                        isRecognizing = isRecognizing,
                        onDismissError = { ocrErrorMessage = null },
                        onRetryPickPhoto = { launchGallery() }
                    )
                }

                val currentParseResult = parseResult
                if (isRecognizing) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator()
                            Text("スタメン表を読み取り中...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else if (currentParseResult == null) {
                    OcrEmptyPlaceholder(modifier = Modifier.fillMaxWidth().weight(1f))
                } else {
                    val res = currentParseResult
                    // 行数・データ数整合性チェックフィードバックカード
                    val currentStarterCount = editableRows.count { !it.row.isReserve && it.row.name.isNotBlank() }
                    val isNowMatched = res.detectedTableRowCount > 0 &&
                        currentStarterCount == res.detectedTableRowCount &&
                        editableRows.filter { !it.row.isReserve }.all { it.row.name.isNotBlank() }
                    OcrResultFeedbackCard(
                        result = res,
                        isMatched = isNowMatched,
                        rawOcrText = rawOcrText
                    )

                    // 認識結果の編集リスト
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        itemsIndexed(editableRows, key = { _, item -> item.uid }) { _, item ->
                            OcrEditableRowCard(
                                row = item.row,
                                onUpdate = { updated ->
                                    val idx = editableRows.indexOfFirst { it.uid == item.uid }
                                    if (idx in editableRows.indices) {
                                        editableRows[idx] = item.copy(row = updated)
                                    }
                                },
                                onDelete = {
                                    val idx = editableRows.indexOfFirst { it.uid == item.uid }
                                    if (idx in editableRows.indices) {
                                        editableRows.removeAt(idx)
                                    }
                                }
                            )
                        }
                        item {
                            OutlinedButton(
                                onClick = {
                                    val nextOrder = (editableRows.map { it.row }.filter { !it.isReserve }.maxOfOrNull { it.battingOrder ?: 0 } ?: 0) + 1
                                    editableRows.add(
                                        wrapRow(
                                            ParsedLineupRow(
                                                battingOrder = if (nextOrder <= 15) nextOrder else null,
                                                position = "",
                                                name = "",
                                                uniformNumber = null,
                                                isReserve = nextOrder > 15
                                            )
                                        )
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("行を手動追加")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OcrEditableRowCard(
    row: ParsedLineupRow,
    onUpdate: (ParsedLineupRow) -> Unit,
    onDelete: () -> Unit
) {
    var expandedPos by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (row.name.isBlank()) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 打順 / 控え
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (row.isReserve) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = if (row.isReserve) "控え" else "${row.battingOrder ?: "-"}番",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                // 守備位置セレクタ
                Box {
                    OutlinedButton(
                        onClick = { expandedPos = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) {
                        Text(
                            text = if (row.position.isBlank()) "守備未設定" else row.position.toPositionJapanese(),
                            fontSize = 12.sp
                        )
                    }
                    DropdownMenu(expanded = expandedPos, onDismissRequest = { expandedPos = false }) {
                        DropdownMenuItem(
                            text = { Text("未設定") },
                            onClick = {
                                onUpdate(row.copy(position = ""))
                                expandedPos = false
                            }
                        )
                        PositionUtils.selectionList.forEach { pos ->
                            DropdownMenuItem(
                                text = { Text(pos.toPositionJapanese()) },
                                onClick = {
                                    onUpdate(row.copy(position = pos))
                                    expandedPos = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = "行を削除",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = row.name,
                    onValueChange = { onUpdate(row.copy(name = it)) },
                    label = { Text("選手名") },
                    singleLine = true,
                    shape = AppInputFieldShape,
                    modifier = Modifier.weight(1.7f)
                )
                OutlinedTextField(
                    value = row.uniformNumber?.toString() ?: "",
                    onValueChange = { v ->
                        val digits = v.filter { it.isDigit() }.take(3)
                        onUpdate(row.copy(uniformNumber = digits.toIntOrNull()))
                    },
                    label = { Text("背番号") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = AppInputFieldShape,
                    modifier = Modifier.weight(0.9f)
                )
            }
        }
    }
}

private fun createTempOcrPhotoFileAndUri(context: Context): Pair<File, Uri> {
    val file = ShareFileHelper.createSharedFile(
        context = context,
        subDir = "ocr",
        rawFileName = "ocr_lineup_${System.currentTimeMillis()}",
        extension = "jpg"
    )
    val uri = FileProvider.getUriForFile(
        context,
        ShareFileHelper.fileProviderAuthority(context),
        file
    )
    return file to uri
}

@Composable
private fun OcrEmptyPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(
                Icons.Outlined.CameraAlt,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "スタメン表（メンバー表）を撮影してください",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "格子状の表から「打順・守備位置・名前・背番号」を自動読み取りします。\n列名（打順・守備・氏名・背番号など）がある場合は自動で列を判別します。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OcrResultFeedbackCard(
    result: LineupOcrParseResult,
    isMatched: Boolean,
    rawOcrText: String?
) {
    var showRawText by remember(rawOcrText, result.detectedTableRowCount) {
        mutableStateOf(result.detectedTableRowCount == 0 && !rawOcrText.isNullOrBlank())
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (isMatched) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
        },
        border = BorderStroke(
            1.dp,
            if (isMatched) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = result.feedbackMessage,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (isMatched) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
            )
            if (result.detectedHeaderColumns.isNotEmpty()) {
                val colsText = result.detectedHeaderColumns.entries.joinToString(" / ") { (role, raw) ->
                    "${role.displayName}($raw)"
                }
                Text(
                    text = "検出列: $colsText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (result.detailWarnings.isNotEmpty()) {
                Text(
                    text = "確認項目: ${result.detailWarnings.take(4).joinToString(" / ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            val raw = rawOcrText?.trim().orEmpty()
            TextButton(
                onClick = { showRawText = !showRawText },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Text(
                    text = if (showRawText) "OCR生テキストを隠す" else "OCR生テキストを確認",
                    style = MaterialTheme.typography.labelSmall
                )
            }
            if (showRawText) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                ) {
                    Text(
                        text = raw.ifBlank { "（文字が1件も認識されませんでした）" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OcrErrorCard(
    message: String,
    isRecognizing: Boolean,
    onDismissError: () -> Unit,
    onRetryPickPhoto: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "読み取りエラー",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                TextButton(onClick = onDismissError) {
                    Text("閉じる")
                }
                FilledTonalButton(
                    onClick = onRetryPickPhoto,
                    enabled = !isRecognizing,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("別の写真を選択")
                }
            }
        }
    }
}
