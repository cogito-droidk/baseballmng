package com.example.baseballscoresheet.ui.practicetools

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player as Media3Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.baseballscoresheet.data.FormCheckAnalyzer
import com.example.baseballscoresheet.data.FormCheckLandmarks
import com.example.baseballscoresheet.data.FormCheckMode
import com.example.baseballscoresheet.data.FormCheckRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PoseFrame
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val FRAME_STEP_MS = 33L
private val PLAYBACK_SPEEDS = listOf(1.0f, 0.5f, 0.25f)

private val SKELETON_EDGES: List<Pair<Int, Int>> = listOf(
    FormCheckLandmarks.LEFT_SHOULDER to FormCheckLandmarks.RIGHT_SHOULDER,
    FormCheckLandmarks.LEFT_SHOULDER to FormCheckLandmarks.LEFT_HIP,
    FormCheckLandmarks.RIGHT_SHOULDER to FormCheckLandmarks.RIGHT_HIP,
    FormCheckLandmarks.LEFT_HIP to FormCheckLandmarks.RIGHT_HIP,
    FormCheckLandmarks.LEFT_SHOULDER to FormCheckLandmarks.LEFT_ELBOW,
    FormCheckLandmarks.LEFT_ELBOW to FormCheckLandmarks.LEFT_WRIST,
    FormCheckLandmarks.RIGHT_SHOULDER to FormCheckLandmarks.RIGHT_ELBOW,
    FormCheckLandmarks.RIGHT_ELBOW to FormCheckLandmarks.RIGHT_WRIST,
    FormCheckLandmarks.LEFT_HIP to FormCheckLandmarks.LEFT_KNEE,
    FormCheckLandmarks.LEFT_KNEE to FormCheckLandmarks.LEFT_ANKLE,
    FormCheckLandmarks.RIGHT_HIP to FormCheckLandmarks.RIGHT_KNEE,
    FormCheckLandmarks.RIGHT_KNEE to FormCheckLandmarks.RIGHT_ANKLE
)

/** 診断項目タップ等で外部から左右同時シークを指示するトリガー。 */
internal data class CompareSeekRequest(
    val leftMs: Long,
    val rightMs: Long,
    val nonce: Long
)

@OptIn(UnstableApi::class)
@Composable
internal fun FormCheckTab(
    players: List<Player>,
    records: List<FormCheckRecord>,
    onSaveRecord: suspend (FormCheckRecord) -> Boolean,
    onDeleteRecord: suspend (Long) -> Boolean = { false },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var selectedPlayerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedModeIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedMode = FormCheckMode.entries[selectedModeIndex.coerceIn(0, FormCheckMode.entries.lastIndex)]

    var showSkeleton by rememberSaveable { mutableStateOf(true) }
    var speedIndex by rememberSaveable { mutableIntStateOf(0) }
    val playbackSpeed = PLAYBACK_SPEEDS[speedIndex.coerceIn(0, PLAYBACK_SPEEDS.lastIndex)]
    var compareMode by rememberSaveable { mutableStateOf(false) }

    var currentRecordsByMode by remember { mutableStateOf<Map<FormCheckMode, FormCheckRecord>>(emptyMap()) }
    var selectedHistoryId by remember { mutableStateOf<Long?>(null) }
    var deleteTarget by remember { mutableStateOf<FormCheckRecord?>(null) }
    var compareSeekRequest by remember { mutableStateOf<CompareSeekRequest?>(null) }

    var isExtracting by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var extractProgress by remember { mutableFloatStateOf(0f) }
    var extractErrorMessage by remember { mutableStateOf<String?>(null) }
    var modelMissing by remember { mutableStateOf(false) }
    var videoUnavailable by remember { mutableStateOf(false) }

    var positionMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var selectedItemKey by remember { mutableStateOf<String?>(null) }

    val historyForSelection = remember(records, selectedPlayerId, selectedMode) {
        records
            .filter { it.playerId == selectedPlayerId && it.mode == selectedMode }
            .sortedByDescending { it.measuredAt }
    }
    val unsavedCurrent = currentRecordsByMode[selectedMode]
    val leftRecord: FormCheckRecord? = unsavedCurrent ?: historyForSelection.firstOrNull()
    val compareCandidates = remember(historyForSelection, leftRecord?.id) {
        historyForSelection.filter { it.id != leftRecord?.id }
    }
    val selectedHistory = remember(compareCandidates, selectedHistoryId) {
        compareCandidates.firstOrNull { it.id == selectedHistoryId } ?: compareCandidates.firstOrNull()
    }
    val canCompare = leftRecord != null && selectedHistory != null
    val activeCompareMode = compareMode && canCompare
    val displayedRecord: FormCheckRecord? = if (!activeCompareMode && selectedHistoryId != null) {
        historyForSelection.firstOrNull { it.id == selectedHistoryId } ?: leftRecord
    } else {
        leftRecord
    }

    LaunchedEffect(Unit) {
        modelMissing = !FormCheckPoseExtractor.hasModelAsset(context)
    }

    val singlePlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply { repeatMode = Media3Player.REPEAT_MODE_OFF }
    }
    DisposableEffect(singlePlayer) {
        val listener = object : Media3Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                videoUnavailable = true
                isPlaying = false
            }
        }
        singlePlayer.addListener(listener)
        onDispose {
            singlePlayer.removeListener(listener)
            singlePlayer.release()
        }
    }

    LaunchedEffect(playbackSpeed) { singlePlayer.setPlaybackSpeed(playbackSpeed) }
    LaunchedEffect(activeCompareMode) {
        if (activeCompareMode) {
            singlePlayer.pause()
            isPlaying = false
        }
    }
    LaunchedEffect(displayedRecord?.videoUri, displayedRecord?.id, activeCompareMode) {
        if (activeCompareMode) return@LaunchedEffect
        val rec = displayedRecord
        videoUnavailable = false
        positionMs = 0L
        selectedItemKey = rec?.diagnosis?.focusItem?.key
        if (rec == null || rec.videoUri.isBlank()) {
            singlePlayer.stop()
            singlePlayer.clearMediaItems()
            return@LaunchedEffect
        }
        runCatching {
            singlePlayer.setMediaItem(MediaItem.fromUri(Uri.parse(rec.videoUri)))
            singlePlayer.prepare()
            singlePlayer.playWhenReady = false
        }.onFailure { videoUnavailable = true }
    }
    LaunchedEffect(isPlaying, videoUnavailable, activeCompareMode) {
        if (isPlaying && !videoUnavailable && !activeCompareMode) {
            while (true) {
                positionMs = singlePlayer.currentPosition.coerceAtLeast(0L)
                delay(50L)
            }
        }
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        selectedHistoryId = null
        isExtracting = true
        extractProgress = 0f
        extractErrorMessage = null
        videoUnavailable = false
        val targetMode = selectedMode
        val targetPlayerId = selectedPlayerId
        coroutineScope.launch {
            val res = FormCheckPoseExtractor.extract(context, uri) { progress ->
                withContext(Dispatchers.Main.immediate) { extractProgress = progress }
            }
            when (res) {
                is FormCheckPoseExtractor.ExtractionResult.ModelMissing -> {
                    modelMissing = true
                    AppToast.show("モデルファイルが見つかりません")
                }

                is FormCheckPoseExtractor.ExtractionResult.Error -> {
                    extractErrorMessage = res.message
                    AppToast.show(res.message)
                }

                is FormCheckPoseExtractor.ExtractionResult.Success -> {
                    modelMissing = false
                    extractErrorMessage = null
                    val diagnosis = FormCheckAnalyzer.analyze(targetMode, res.frames)
                    val record = FormCheckRecord(
                        id = System.currentTimeMillis(),
                        playerId = targetPlayerId,
                        mode = targetMode,
                        videoUri = uri.toString(),
                        durationMs = res.durationMs,
                        measuredAt = System.currentTimeMillis(),
                        frames = res.frames,
                        diagnosis = diagnosis
                    )
                    currentRecordsByMode = currentRecordsByMode + (targetMode to record)
                    selectedItemKey = diagnosis.focusItem.key
                    AppToast.show("解析が完了しました（${res.frames.size}フレーム）")
                }
            }
            isExtracting = false
        }
    }

    fun seekSingle(targetMs: Long) {
        val duration = (displayedRecord?.durationMs ?: 0L).coerceAtLeast(1L)
        val clamped = targetMs.coerceIn(0L, duration)
        positionMs = clamped
        if (!videoUnavailable) {
            singlePlayer.pause()
            singlePlayer.seekTo(clamped)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        CompactPlayerSelectorBar(
            players = players,
            selectedPlayerId = selectedPlayerId,
            onSelectPlayer = { newId ->
                if (newId != selectedPlayerId) {
                    selectedPlayerId = newId
                    currentRecordsByMode = emptyMap()
                    selectedHistoryId = null
                    compareMode = false
                    extractErrorMessage = null
                }
            },
            pbBadgeText = null,
            onPbClick = null
        )

        FormCheckModeAndPickRow(
            selectedModeIndex = selectedModeIndex,
            isExtracting = isExtracting,
            onSelectMode = { index, _ ->
                selectedModeIndex = index
                selectedHistoryId = null
                compareMode = false
                extractErrorMessage = null
            },
            onPickVideo = { pickVideoLauncher.launch(arrayOf("video/*")) }
        )

        if (modelMissing) {
            FormCheckNoticeBanner(
                text = "モデルファイルが見つかりません（assets/pose_landmarker_lite.task を配置してください）",
                isError = true
            )
        }
        extractErrorMessage?.let { FormCheckNoticeBanner(text = it, isError = true) }
        if (isExtracting) FormCheckExtractingCard(progress = extractProgress)

        val currentLeft = leftRecord
        if (currentLeft == null) {
            FormCheckEmptyGuideCard()
        } else {
            FormCheckActiveContent(
                currentLeft = currentLeft,
                displayedRecord = displayedRecord,
                unsavedCurrent = unsavedCurrent,
                historyForSelection = historyForSelection,
                compareCandidates = compareCandidates,
                selectedHistory = selectedHistory,
                selectedHistoryId = selectedHistoryId,
                canCompare = canCompare,
                activeCompareMode = activeCompareMode,
                singlePlayer = singlePlayer,
                positionMs = positionMs,
                isPlaying = isPlaying,
                videoUnavailable = videoUnavailable,
                showSkeleton = showSkeleton,
                playbackSpeed = playbackSpeed,
                isSaving = isSaving,
                compareSeekRequest = compareSeekRequest,
                selectedItemKey = selectedItemKey,
                onToggleCompare = { compareMode = it },
                onSelectCurrent = { selectedHistoryId = null },
                onSelectHistory = { selectedHistoryId = it },
                onRequestDelete = { deleteTarget = it },
                onCycleSpeed = { speedIndex = (speedIndex + 1) % PLAYBACK_SPEEDS.size },
                onToggleSkeleton = { showSkeleton = !showSkeleton },
                onSeekSingle = ::seekSingle,
                onTogglePlaySingle = {
                    if (!videoUnavailable) {
                        if (singlePlayer.isPlaying) singlePlayer.pause() else singlePlayer.play()
                    }
                },
                onSaveUnsaved = { toSave ->
                    isSaving = true
                    coroutineScope.launch {
                        val saved = saveFormCheckWithVideoCopy(context, toSave, records, onSaveRecord)
                        if (saved) currentRecordsByMode = currentRecordsByMode - selectedMode
                        isSaving = false
                    }
                },
                onSelectItem = { itemKey, leftMs, rightMs ->
                    selectedItemKey = itemKey
                    if (activeCompareMode && rightMs != null) {
                        compareSeekRequest = CompareSeekRequest(leftMs, rightMs, System.nanoTime())
                    } else {
                        seekSingle(leftMs)
                    }
                }
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    deleteTarget?.let { target ->
        FormCheckDeleteConfirmDialog(
            target = target,
            onConfirm = {
                deleteTarget = null
                coroutineScope.launch {
                    val deleted = deleteFormCheckWithCleanup(context, target.id, records, onDeleteRecord)
                    if (deleted && selectedHistoryId == target.id) selectedHistoryId = null
                }
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

private suspend fun saveFormCheckWithVideoCopy(
    context: android.content.Context,
    toSave: FormCheckRecord,
    currentRecords: List<FormCheckRecord>,
    onSaveRecord: suspend (FormCheckRecord) -> Boolean
): Boolean {
    val copiedUri = FormCheckVideoStorage.copyVideoToAppStorage(
        context = context,
        sourceUri = Uri.parse(toSave.videoUri),
        recordId = toSave.id
    )
    val finalRecord = if (copiedUri != null) toSave.copy(videoUri = copiedUri) else toSave
    val ok = onSaveRecord(finalRecord)
    if (ok) {
        val nextRecords = FormCheckAnalyzer.upsertRecord(currentRecords, finalRecord)
        FormCheckVideoStorage.cleanupOrphanedVideos(context, nextRecords)
        AppToast.show("フォーム解析を保存しました")
    } else {
        AppToast.show("保存に失敗しました")
    }
    return ok
}

private suspend fun deleteFormCheckWithCleanup(
    context: android.content.Context,
    targetId: Long,
    currentRecords: List<FormCheckRecord>,
    onDeleteRecord: suspend (Long) -> Boolean
): Boolean {
    val ok = onDeleteRecord(targetId)
    if (ok) {
        val remaining = currentRecords.filterNot { it.id == targetId }
        FormCheckVideoStorage.cleanupOrphanedVideos(context, remaining)
        AppToast.show("記録を削除しました")
    } else {
        AppToast.show("削除に失敗しました")
    }
    return ok
}

@Composable
private fun FormCheckDeleteConfirmDialog(
    target: FormCheckRecord,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val date = formatPracticeSessionDate(target.measuredAt)
    DeleteConfirmDialog(
        content = DeleteConfirmContent(
            title = "フォーム記録を削除",
            message = "${target.mode.label}の記録（${date.ifEmpty { "保存済み" }}）を削除しますか？"
        ),
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun FormCheckActiveContent(
    currentLeft: FormCheckRecord,
    displayedRecord: FormCheckRecord?,
    unsavedCurrent: FormCheckRecord?,
    historyForSelection: List<FormCheckRecord>,
    compareCandidates: List<FormCheckRecord>,
    selectedHistory: FormCheckRecord?,
    selectedHistoryId: Long?,
    canCompare: Boolean,
    activeCompareMode: Boolean,
    singlePlayer: ExoPlayer,
    positionMs: Long,
    isPlaying: Boolean,
    videoUnavailable: Boolean,
    showSkeleton: Boolean,
    playbackSpeed: Float,
    isSaving: Boolean,
    compareSeekRequest: CompareSeekRequest?,
    selectedItemKey: String?,
    onToggleCompare: (Boolean) -> Unit,
    onSelectCurrent: () -> Unit,
    onSelectHistory: (Long) -> Unit,
    onRequestDelete: (FormCheckRecord) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSkeleton: () -> Unit,
    onSeekSingle: (Long) -> Unit,
    onTogglePlaySingle: () -> Unit,
    onSaveUnsaved: (FormCheckRecord) -> Unit,
    onSelectItem: (itemKey: String, leftMs: Long, rightMs: Long?) -> Unit
) {
    FormCheckViewAndHistoryRow(
        canCompare = canCompare,
        activeCompareMode = activeCompareMode,
        historyItems = if (activeCompareMode) compareCandidates else historyForSelection,
        selectedHistoryId = if (activeCompareMode) selectedHistory?.id else selectedHistoryId,
        hasUnsaved = unsavedCurrent != null,
        onToggleCompare = onToggleCompare,
        onSelectCurrent = onSelectCurrent,
        onSelectHistory = onSelectHistory,
        onRequestDelete = onRequestDelete
    )

    if (activeCompareMode && selectedHistory != null) {
        FormCheckCompareSection(
            leftRecord = currentLeft,
            rightRecord = selectedHistory,
            showSkeleton = showSkeleton,
            playbackSpeed = playbackSpeed,
            seekRequest = compareSeekRequest,
            onCycleSpeed = onCycleSpeed,
            onToggleSkeleton = onToggleSkeleton
        )
    } else if (displayedRecord != null) {
        if (videoUnavailable) {
            FormCheckNoticeBanner(
                text = "動画ファイルが見つかりません（骨格データのみ表示）",
                isError = false
            )
        }
        val activeFrame = remember(displayedRecord.frames, positionMs) {
            displayedRecord.frames.minByOrNull { kotlin.math.abs(it.timeMs - positionMs) }
        }
        val baselineNoseY = remember(displayedRecord.frames) {
            FormCheckAnalyzer.estimateBaselineNoseY(displayedRecord.frames)
        }
        FormCheckPlayerSection(
            exoPlayer = singlePlayer,
            durationMs = displayedRecord.durationMs.coerceAtLeast(1L),
            positionMs = positionMs,
            isPlaying = isPlaying,
            videoUnavailable = videoUnavailable,
            showSkeleton = showSkeleton,
            playbackSpeed = playbackSpeed,
            activeFrame = activeFrame,
            baselineNoseY = baselineNoseY,
            canSave = unsavedCurrent != null && selectedHistoryId == null && !isSaving,
            onSeek = onSeekSingle,
            onTogglePlay = onTogglePlaySingle,
            onCycleSpeed = onCycleSpeed,
            onToggleSkeleton = onToggleSkeleton,
            onSave = {
                val toSave = unsavedCurrent ?: return@FormCheckPlayerSection
                onSaveUnsaved(toSave)
            }
        )
    }

    val diagSource = if (activeCompareMode) currentLeft else (displayedRecord ?: currentLeft)
    FormCheckDiagnosisSection(
        diagnosis = diagSource.diagnosis,
        selectedItemKey = selectedItemKey,
        previousDiagnosis = selectedHistory?.takeIf { it.id != diagSource.id }?.diagnosis,
        onSeekToItem = { item ->
            val rightMs = if (activeCompareMode && selectedHistory != null) {
                selectedHistory.diagnosis.items.firstOrNull { it.key == item.key }?.keyFrameMs ?: item.keyFrameMs
            } else {
                null
            }
            onSelectItem(item.key, item.keyFrameMs, rightMs)
        }
    )
}

@Composable
private fun FormCheckModeAndPickRow(
    selectedModeIndex: Int,
    isExtracting: Boolean,
    onSelectMode: (Int, FormCheckMode) -> Unit,
    onPickVideo: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
            FormCheckMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = index == selectedModeIndex,
                    onClick = { if (selectedModeIndex != index) onSelectMode(index, mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, FormCheckMode.entries.size),
                    icon = {},
                    label = { Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
        Button(
            onClick = onPickVideo,
            enabled = !isExtracting,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) { Text(text = "動画を選ぶ", maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun FormCheckViewAndHistoryRow(
    canCompare: Boolean,
    activeCompareMode: Boolean,
    historyItems: List<FormCheckRecord>,
    selectedHistoryId: Long?,
    hasUnsaved: Boolean,
    onToggleCompare: (Boolean) -> Unit,
    onSelectCurrent: () -> Unit,
    onSelectHistory: (Long) -> Unit,
    onRequestDelete: (FormCheckRecord) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (canCompare) {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                FilterChip(
                    selected = !activeCompareMode,
                    onClick = { onToggleCompare(false) },
                    label = { Text("1動画", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                )
                FilterChip(
                    selected = activeCompareMode,
                    onClick = { onToggleCompare(true) },
                    label = { Text("2動画比較", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                )
            }
        }
        if (historyItems.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!activeCompareMode && hasUnsaved) {
                    FilterChip(
                        selected = selectedHistoryId == null,
                        onClick = onSelectCurrent,
                        label = { Text("今回(未保存)", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                }
                historyItems.forEach { rec ->
                    val date = formatPracticeSessionDate(rec.measuredAt).ifEmpty { "履歴" }
                    val selected = selectedHistoryId == rec.id || (activeCompareMode && selectedHistoryId == null && rec == historyItems.first())
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectHistory(rec.id) },
                        label = { Text(date, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                    if (!activeCompareMode && selected) {
                        TextButton(
                            onClick = { onRequestDelete(rec) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "削除",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormCheckNoticeBanner(text: String, isError: Boolean) {
    val bg = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(shape = RoundedCornerShape(10.dp), color = bg, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = fg,
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 8.dp)
        )
    }
}

@Composable
private fun FormCheckExtractingCard(progress: Float) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            val percent = (progress * 100f).toInt().coerceIn(0, 100)
            Text(
                text = "骨格データを解析中… $percent%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun FormCheckEmptyGuideCard() {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text(text = "動画を選んでフォームチェック", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = "真横から全身が入るように（60fps撮影がおすすめ・先頭6秒を解析）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun FormCheckPlayerSection(
    exoPlayer: ExoPlayer,
    durationMs: Long,
    positionMs: Long,
    isPlaying: Boolean,
    videoUnavailable: Boolean,
    showSkeleton: Boolean,
    playbackSpeed: Float,
    activeFrame: PoseFrame?,
    baselineNoseY: Float?,
    canSave: Boolean,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSkeleton: () -> Unit,
    onSave: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black)
        ) {
            if (!videoUnavailable) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            player = exoPlayer
                        }
                    },
                    update = { view -> if (view.player !== exoPlayer) view.player = exoPlayer },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (showSkeleton) {
                SkeletonOverlayCanvas(frame = activeFrame, baselineNoseY = baselineNoseY, modifier = Modifier.fillMaxSize())
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text(text = formatMs(positionMs), style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
            Slider(
                value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..durationMs.toFloat(),
                modifier = Modifier.weight(1f)
            )
            Text(text = formatMs(durationMs), style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = { onSeek(positionMs - FRAME_STEP_MS) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) { Text("-1コマ", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
            Button(
                onClick = onTogglePlay,
                enabled = !videoUnavailable,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.weight(1.2f)
            ) { Text(if (isPlaying) "停止" else "再生", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
            FilledTonalButton(
                onClick = { onSeek(positionMs + FRAME_STEP_MS) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) { Text("+1コマ", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onCycleSpeed,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) { Text("${playbackSpeed}x", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, maxLines = 1) }
            OutlinedButton(
                onClick = onToggleSkeleton,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) { Text(if (showSkeleton) "骨格 ON" else "骨格 OFF", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
            if (canSave) {
                FilledTonalButton(
                    onClick = onSave,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1.3f)
                ) { Text("この解析を保存", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
            }
        }
    }
}

@Composable
internal fun SkeletonOverlayCanvas(
    frame: PoseFrame?,
    baselineNoseY: Float?,
    modifier: Modifier = Modifier
) {
    val lineColor = Color(0xFF4ADE80)
    val jointColor = Color(0xFFFFFFFF)
    val baselineColor = Color(0xFFFACC15).copy(alpha = 0.7f)

    Canvas(modifier = modifier) {
        if (baselineNoseY != null) {
            val y = (baselineNoseY * size.height).coerceIn(0f, size.height)
            drawLine(
                color = baselineColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            )
        }
        val landmarks = frame?.landmarks ?: return@Canvas
        SKELETON_EDGES.forEach { (fromIdx, toIdx) ->
            val a = landmarks[fromIdx]
            val b = landmarks[toIdx]
            if (a != null && b != null) {
                drawLine(
                    color = lineColor,
                    start = Offset(a.x * size.width, a.y * size.height),
                    end = Offset(b.x * size.width, b.y * size.height),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )
            }
        }
        landmarks.forEach { (idx, pt) ->
            val radius = if (idx == FormCheckLandmarks.NOSE) 8f else 5f
            val color = if (idx == FormCheckLandmarks.NOSE) Color(0xFFFACC15) else jointColor
            drawCircle(color = color, radius = radius, center = Offset(pt.x * size.width, pt.y * size.height))
        }
    }
}
