package com.example.baseballscoresheet.ui.setup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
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
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val OCR_LOG_TAG = "LineupOcr"
private const val OCR_MAX_DIMENSION_PX = 2048

private data class DecodedOcrImage(
    val bitmap: Bitmap,
    val rotationDegrees: Int
)

/**
 * 相手チームスタメン表を写真撮影／画像選択し、ML Kit 日本語OCRで自動認識・整合性チェック・編集して一括登録するダイアログ。
 */
@OptIn(ExperimentalMaterial3Api::class)
private data class EditableOcrRow(
    val uid: Long,
    val row: ParsedLineupRow
)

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
    var activeRecognizer by remember { mutableStateOf<com.google.mlkit.vision.text.TextRecognizer?>(null) }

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
        isRecognizing = true
        scope.launch {
            var decodedBitmap: Bitmap? = null
            val recycled = AtomicBoolean(false)
            fun recycleBitmapOnce() {
                if (recycled.compareAndSet(false, true)) {
                    runCatching { decodedBitmap?.recycle() }
                    decodedBitmap = null
                }
            }
            try {
                val inputImage = withContext(Dispatchers.IO) {
                    val decoded = decodeSampledBitmapForOcr(context, uri, maxDimensionPx = OCR_MAX_DIMENSION_PX)
                    if (decoded != null) {
                        decodedBitmap = decoded.bitmap
                        InputImage.fromBitmap(decoded.bitmap, decoded.rotationDegrees)
                    } else {
                        InputImage.fromFilePath(context, uri)
                    }
                }
                if (disposed.get()) {
                    recycleBitmapOnce()
                    deleteTempCaptureFile(tempFileToDelete)
                    return@launch
                }
                val recognizer = TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
                activeRecognizer = recognizer
                recognizer.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        recycleBitmapOnce()
                        if (disposed.get()) {
                            runCatching { recognizer.close() }
                            deleteTempCaptureFile(tempFileToDelete)
                            return@addOnSuccessListener
                        }
                        activeRecognizer = null
                        val boxes = extractOcrTextBoxes(visionText)
                        val result = LineupOcrParser.parse(boxes, expectedStarterCount = expectedStarterCount)
                        parseResult = result
                        ocrErrorMessage = null
                        editableRows.clear()
                        editableRows.addAll(result.rows.map(::wrapRow))
                        isRecognizing = false
                        runCatching { recognizer.close() }
                        deleteTempCaptureFile(tempFileToDelete)
                    }
                    .addOnFailureListener { e ->
                        Log.e(OCR_LOG_TAG, "ML Kit OCR failed for uri=$uri", e)
                        recycleBitmapOnce()
                        runCatching { recognizer.close() }
                        deleteTempCaptureFile(tempFileToDelete)
                        if (disposed.get()) return@addOnFailureListener
                        activeRecognizer = null
                        isRecognizing = false
                        val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                        ocrErrorMessage = "OCR読み取りに失敗しました。\n詳細: $detail"
                    }
                    .addOnCanceledListener {
                        Log.e(OCR_LOG_TAG, "ML Kit OCR canceled for uri=$uri")
                        recycleBitmapOnce()
                        runCatching { recognizer.close() }
                        deleteTempCaptureFile(tempFileToDelete)
                        if (disposed.get()) return@addOnCanceledListener
                        activeRecognizer = null
                        isRecognizing = false
                        ocrErrorMessage = "OCR処理がキャンセルされました。もう一度お試しください。"
                    }
            } catch (e: CancellationException) {
                recycleBitmapOnce()
                runCatching { activeRecognizer?.close() }
                activeRecognizer = null
                isRecognizing = false
                deleteTempCaptureFile(tempFileToDelete)
                throw e
            } catch (e: Exception) {
                Log.e(OCR_LOG_TAG, "Failed to load or decode image for OCR: uri=$uri", e)
                recycleBitmapOnce()
                runCatching { activeRecognizer?.close() }
                activeRecognizer = null
                isRecognizing = false
                deleteTempCaptureFile(tempFileToDelete)
                val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                ocrErrorMessage = "画像の読み込みに失敗しました。別の画像でお試しください。\n詳細: $detail"
            } catch (e: OutOfMemoryError) {
                Log.e(OCR_LOG_TAG, "OutOfMemoryError while decoding OCR image: uri=$uri", e)
                recycleBitmapOnce()
                runCatching { activeRecognizer?.close() }
                activeRecognizer = null
                isRecognizing = false
                deleteTempCaptureFile(tempFileToDelete)
                val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "OutOfMemoryError"
                ocrErrorMessage = "画像が大きすぎるためメモリ不足で読み込めませんでした。\n詳細: $detail"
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
                    OcrResultFeedbackCard(result = res, isMatched = isNowMatched)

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

private fun decodeSampledBitmapForOcr(
    context: Context,
    uri: Uri,
    maxDimensionPx: Int = OCR_MAX_DIMENSION_PX
): DecodedOcrImage? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcW = info.size.width
            val srcH = info.size.height
            val maxSide = maxOf(srcW, srcH)
            if (maxSide > maxDimensionPx && srcW > 0 && srcH > 0) {
                val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
                val targetW = (srcW * scale).toInt().coerceAtLeast(1)
                val targetH = (srcH * scale).toInt().coerceAtLeast(1)
                decoder.setTargetSize(targetW, targetH)
            }
        }
        return DecodedOcrImage(bitmap = bitmap, rotationDegrees = 0)
    }

    val tempFile = File.createTempFile("ocr_pick_", ".tmp", context.cacheDir)
    try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: return null

        val orientation = runCatching {
            ExifInterface(tempFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val rotationDegrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null
        var sampleSize = 1
        while (srcW / sampleSize > maxDimensionPx || srcH / sampleSize > maxDimensionPx) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts) ?: return null
        return DecodedOcrImage(bitmap = bitmap, rotationDegrees = rotationDegrees)
    } finally {
        runCatching { tempFile.delete() }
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
    isMatched: Boolean
) {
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

private fun extractOcrTextBoxes(visionText: com.google.mlkit.vision.text.Text): List<OcrTextBox> {
    val boxes = mutableListOf<OcrTextBox>()
    for (block in visionText.textBlocks) {
        for (line in block.lines) {
            // 1行内に複数列がスペース区切りで繋がるケースを Element 単位に分解して精度を上げる
            if (line.elements.size >= 2) {
                for (el in line.elements) {
                    val rect = el.boundingBox ?: continue
                    boxes.add(
                        OcrTextBox(
                            text = el.text,
                            left = rect.left.toFloat(),
                            top = rect.top.toFloat(),
                            right = rect.right.toFloat(),
                            bottom = rect.bottom.toFloat()
                        )
                    )
                }
            } else {
                val rect = line.boundingBox ?: continue
                boxes.add(
                    OcrTextBox(
                        text = line.text,
                        left = rect.left.toFloat(),
                        top = rect.top.toFloat(),
                        right = rect.right.toFloat(),
                        bottom = rect.bottom.toFloat()
                    )
                )
            }
        }
    }
    return boxes
}
