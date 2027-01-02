package com.example.baseballscoresheet.ui.drill

import com.example.baseballscoresheet.ui.components.UnsavedChangesDialog
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import android.net.Uri
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.safeLaunch
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.AddPhotoAlternate
import com.example.baseballscoresheet.ui.icons.outlined.Image
import com.example.baseballscoresheet.ui.icons.outlined.Link
import com.example.baseballscoresheet.ui.icons.outlined.Save
import com.example.baseballscoresheet.ui.icons.outlined.StarBorder
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.example.baseballscoresheet.DrillNoteDetail
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.DrillNote
import com.example.baseballscoresheet.data.PracticeCategories
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.util.SecurityUtils
import kotlinx.coroutines.launch

private data class DrillNoteEditSnapshot(
    val title: String,
    val category: String,
    val targetLevel: String,
    val estimatedMinutesText: String,
    val description: String,
    val videoUrl: String,
    val keyPoints: List<String>,
    val imageUris: List<String>,
    val isFavorite: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrillNoteEditScreen(
    noteId: Long,
    repository: DataRepository,
    onItemClick: (NavKey) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drillNotes by repository.drillNotes.collectAsState()

    val isNew = noteId == 0L
    val existingNote = remember(drillNotes, noteId) {
        drillNotes.find { it.id == noteId }
    }

    var title by androidx.compose.runtime.saveable.rememberSaveable(noteId) { mutableStateOf(existingNote?.title ?: "") }
    var category by androidx.compose.runtime.saveable.rememberSaveable(noteId) { mutableStateOf(existingNote?.category ?: PracticeCategories.DRILL_CATEGORIES.first()) }
    var targetLevel by androidx.compose.runtime.saveable.rememberSaveable(noteId) { mutableStateOf(existingNote?.targetLevel ?: "全体") }
    var estimatedMinutesText by androidx.compose.runtime.saveable.rememberSaveable(noteId) { mutableStateOf((existingNote?.estimatedMinutes ?: 15).toString()) }
    var description by androidx.compose.runtime.saveable.rememberSaveable(noteId) { mutableStateOf(existingNote?.description ?: "") }
    var videoUrl by androidx.compose.runtime.saveable.rememberSaveable(noteId) { mutableStateOf(existingNote?.videoUrl ?: "") }
    var keyPoints by androidx.compose.runtime.saveable.rememberSaveable(
        noteId,
        stateSaver = androidx.compose.runtime.saveable.listSaver(
            save = { it },
            restore = { it.toList() }
        )
    ) { mutableStateOf(existingNote?.keyPoints ?: listOf("")) }
    var imageUris by androidx.compose.runtime.saveable.rememberSaveable(
        noteId,
        stateSaver = androidx.compose.runtime.saveable.listSaver(
            save = { it },
            restore = { it.toList() }
        )
    ) { mutableStateOf(existingNote?.imageUris?.distinct() ?: emptyList()) }
    var isFavorite by androidx.compose.runtime.saveable.rememberSaveable(noteId) { mutableStateOf(existingNote?.isFavorite ?: false) }

    var initialSnapshot by remember(noteId) {
        mutableStateOf(
            DrillNoteEditSnapshot(
                title = existingNote?.title ?: "",
                category = existingNote?.category ?: PracticeCategories.DRILL_CATEGORIES.first(),
                targetLevel = existingNote?.targetLevel ?: "全体",
                estimatedMinutesText = (existingNote?.estimatedMinutes ?: 15).toString(),
                description = existingNote?.description ?: "",
                videoUrl = existingNote?.videoUrl ?: "",
                keyPoints = existingNote?.keyPoints ?: listOf(""),
                imageUris = existingNote?.imageUris?.distinct() ?: emptyList(),
                isFavorite = existingNote?.isFavorite ?: false
            )
        )
    }
    var isInitialized by androidx.compose.runtime.saveable.rememberSaveable(noteId) { mutableStateOf(isNew || existingNote != null) }
    LaunchedEffect(existingNote, noteId) {
        if (!isInitialized && existingNote != null) {
            title = existingNote.title
            category = existingNote.category
            targetLevel = existingNote.targetLevel
            estimatedMinutesText = existingNote.estimatedMinutes.toString()
            description = existingNote.description
            videoUrl = existingNote.videoUrl
            keyPoints = existingNote.keyPoints.ifEmpty { listOf("") }
            imageUris = existingNote.imageUris.distinct()
            isFavorite = existingNote.isFavorite
            initialSnapshot = DrillNoteEditSnapshot(
                title = title,
                category = category,
                targetLevel = targetLevel,
                estimatedMinutesText = estimatedMinutesText,
                description = description,
                videoUrl = videoUrl,
                keyPoints = keyPoints,
                imageUris = imageUris,
                isFavorite = isFavorite
            )
            isInitialized = true
        }
    }
    val hasUnsavedChanges = DrillNoteEditSnapshot(
        title = title,
        category = category,
        targetLevel = targetLevel,
        estimatedMinutesText = estimatedMinutesText,
        description = description,
        videoUrl = videoUrl,
        keyPoints = keyPoints,
        imageUris = imageUris,
        isFavorite = isFavorite
    ) != initialSnapshot
    var showDiscardDialog by remember { mutableStateOf(false) }
    val handleBack: () -> Unit = {
        if (hasUnsavedChanges) showDiscardDialog = true else onBack()
    }
    BackHandler(enabled = hasUnsavedChanges) {
        showDiscardDialog = true
    }

    val categories = PracticeCategories.DRILL_CATEGORIES
    val targetLevels = listOf("全体", "初心者", "低学年", "高学年")

    // ギャラリーから画像選択ランチャー（一時 content:// URI は内部ストレージへ圧縮コピーして永続化）
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val imgDir = java.io.File(context.filesDir, "drill_images").apply { mkdirs() }
                val persistedPaths = uris.mapNotNull { uri ->
                    runCatching {
                        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            android.graphics.BitmapFactory.decodeStream(stream, null, bounds)
                        } ?: return@runCatching null
                        val maxSide = 1280
                        val sampleSize = DrillImageLoader.calculateInSampleSize(bounds, maxSide, maxSide)
                        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sampleSize }
                        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                            android.graphics.BitmapFactory.decodeStream(stream, null, opts)
                        } ?: return@runCatching null
                        val degrees = DrillImageLoader.readExifRotationDegrees(context, uri)
                        val bmp = DrillImageLoader.rotateBitmapIfNeeded(decoded, degrees)
                        val outFile = java.io.File(imgDir, "${java.util.UUID.randomUUID()}.jpg")
                        try {
                            java.io.FileOutputStream(outFile).use { fos ->
                                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, fos)
                            }
                            outFile.absolutePath
                        } catch (e: Throwable) {
                            runCatching { outFile.delete() }
                            throw e
                        } finally {
                            bmp.recycle()
                        }
                    }.getOrNull()
                }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (persistedPaths.isNotEmpty()) {
                        imageUris = (imageUris + persistedPaths).distinct()
                    } else {
                        AppToast.error("画像を読み込めませんでした")
                    }
                }
            }
        }
    }

    var isSaving by remember { mutableStateOf(false) }

    val handleSave: () -> Unit = {
        if (!isSaving) {
            if (title.isBlank()) {
                AppToast.show("タイトルを入力してください")
            } else {
                val trimmedVideoUrl = videoUrl.trim()
                if (trimmedVideoUrl.isNotEmpty() && !SecurityUtils.isAllowedExternalUrl(trimmedVideoUrl)) {
                    AppToast.show("動画URLは http:// または https:// で始まる有効なURLを入力してください")
                } else {
                    isSaving = true
                    val duration = (estimatedMinutesText.toIntOrNull() ?: 15).coerceIn(1, 600)
                    val cleanedPoints = keyPoints.map { it.trim() }.filter { it.isNotEmpty() }
                    val newNote = DrillNote(
                        id = if (isNew) System.currentTimeMillis() else noteId,
                        title = title.trim(),
                        category = category,
                        description = description.trim(),
                        keyPoints = cleanedPoints,
                        imageUris = imageUris,
                        videoUrl = trimmedVideoUrl,
                        targetLevel = targetLevel,
                        estimatedMinutes = duration,
                        isFavorite = isFavorite,
                        createdAt = existingNote?.createdAt ?: System.currentTimeMillis()
                    )
                    scope.launch {
                        try {
                            val saved = repository.insertDrillNote(newNote)
                            if (saved) {
                                AppToast.show(if (isNew) "メモを保存しました" else "変更を保存しました")
                                onBack()
                            } else {
                                AppToast.show("メモの保存に失敗しました")
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            AppToast.show("メモの保存に失敗しました")
                        } finally {
                            isSaving = false
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isNew) "新規ドリル・メモ作成" else "ドリル・メモ編集",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                    }
                },
                actions = {
                    IconButton(onClick = { isFavorite = !isFavorite }) {
                        Icon(
                            if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "お気に入り",
                            tint = if (isFavorite) com.example.baseballscoresheet.theme.FavoriteStar else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    TextButton(onClick = handleSave, enabled = !isSaving) {
                        Text("保存", fontWeight = FontWeight.SemiBold)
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            // 基本情報
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("基本情報", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("タイトル *") },
                            placeholder = { Text("例: 内野ゴロの基本姿勢、送りバントのコツ") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppInputFieldShape
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        Text("カテゴリ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            categories.forEach { cat ->
                                val isSelected = category == cat
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { category = cat },
                                    label = { Text(cat) },
                                    leadingIcon = if (isSelected) {
                                        { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("対象レベル", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    targetLevels.forEach { level ->
                                        val isSelected = targetLevel == level
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { targetLevel = level },
                                            label = { Text(level) }
                                        )
                                    }
                                }
                            }

                            Column(modifier = Modifier.width(100.dp)) {
                                Text("目安時間", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = estimatedMinutesText,
                                    onValueChange = { estimatedMinutesText = it.filter(Char::isDigit).take(3) },
                                    suffix = { Text("分") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = AppInputFieldShape
                                )
                            }
                        }
                    }
                }

            // 画像・写真ストック
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("画像・解説図ストック", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = { imagePickerLauncher.safeLaunch("image/*", context) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("写真から選択")
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (imageUris.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                                    .clickable { imagePickerLauncher.safeLaunch("image/*", context) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Outlined.Image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("端末内の画像やスクリーンショットを追加できます", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(imageUris, key = { _, uri -> uri }) { index, uri ->
                                    Box(modifier = Modifier.size(140.dp, 105.dp)) {
                                        DrillImage(
                                            pathOrUri = uri,
                                            contentDescription = "選択した画像",
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                                        )
                                        IconButton(
                                            onClick = {
                                                imageUris = imageUris.filterIndexed { i, _ -> i != index }
                                            },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(24.dp)
                                                .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                        ) {
                                            Icon(Icons.Outlined.Close, contentDescription = "削除", tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

            // 指導のポイント・子どもに伝える合言葉
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("指導の合言葉・重要ポイント", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            TextButton(
                                onClick = { keyPoints = keyPoints + "" }
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("行を追加")
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        keyPoints.forEachIndexed { index, point ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("${index + 1}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedTextField(
                                    value = point,
                                    onValueChange = { newValue ->
                                        keyPoints = keyPoints.toMutableList().also { it[index] = newValue }
                                    },
                                    placeholder = { Text("例: お尻を落として三角形を作る") },
                                    modifier = Modifier.weight(1f),
                                    shape = AppInputFieldShape,
                                    singleLine = true
                                )
                                if (keyPoints.size > 1) {
                                    IconButton(
                                        onClick = {
                                            keyPoints = keyPoints.filterIndexed { i, _ -> i != index }
                                        }
                                    ) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "削除", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }

            // 詳しい練習内容・メモ
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("詳しい練習内容・説明メモ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            placeholder = { Text("練習の手順、ローテーション方法、意識させることなどを自由にメモ") },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                            shape = AppInputFieldShape
                        )
                    }
                }

            // 参考動画URL
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("参考動画リンク（YouTube等）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = videoUrl,
                            onValueChange = { videoUrl = it },
                            label = { Text("動画URL") },
                            placeholder = { Text("https://www.youtube.com/watch?v=...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppInputFieldShape,
                            leadingIcon = {
                                Icon(Icons.Outlined.Link, contentDescription = null)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showDiscardDialog) {
        UnsavedChangesDialog(
            onDiscard = {
                showDiscardDialog = false
                onBack()
            },
            onDismiss = { showDiscardDialog = false }
        )
    }
}
